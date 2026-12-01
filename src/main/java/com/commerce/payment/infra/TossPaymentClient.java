package com.commerce.payment.infra;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.commerce.global.domain.ApiResponseCode;
import com.commerce.global.domain.ExternalResponseCode;
import com.commerce.global.domain.ApiException;
import com.commerce.payment.application.PaymentGateway;
import com.commerce.payment.application.PgApiException;
import com.commerce.payment.application.PgConnectionException;
import com.commerce.payment.application.PgPayment;
import com.commerce.payment.application.dto.PayConfirmDTO;
import com.commerce.payment.domain.PaymentType;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 연결 실패는 PgConnectionException으로 감싸, 호출하는 쪽이 HTTP 라이브러리를 모르게 한다
@Component
@RequiredArgsConstructor
@Slf4j
public class TossPaymentClient implements PaymentGateway {

	private final RestClient tossRestClient;
	private final ObjectMapper objectMapper;

	@Override
	public PgPayment cancel(String paymentKey, String orderNumber, String cancelReason) {
		try {
			return toPgPayment(tossRestClient.post()
				.uri("/v1/payments/{paymentKey}/cancel", paymentKey)
				// 같은 키로 다시 요청하면 토스가 한 번만 취소하고 같은 응답을 돌려준다.
				// 토스는 API 주소별로 키를 구분하므로 승인과 같은 값(주문번호)을 써도 섞이지 않는다
				.header("Idempotency-Key", orderNumber)
				.body(Map.of("cancelReason", cancelReason))
				.retrieve()
				.onStatus(HttpStatusCode::isError, tossError(ExternalResponseCode.PG_CANCEL_ERROR, "cancel"))
				.body(TossPaymentResponse.class));
		} catch (RestClientException e) {
			log.error("toss cancel exception", e);
			throw connectionFailureOrSelf(e, "toss cancel connection failed");
		}
	}

	// paymentKey로 조회하면 승인 전 결제도 IN_PROGRESS로 보인다. 주문번호 조회는 테스트 키에서 404만 돌아왔다(#10)
	@Override
	public PgPayment getPayment(String paymentKey) {
		try {
			return toPgPayment(tossRestClient.get()
				.uri("/v1/payments/{paymentKey}", paymentKey)
				.retrieve()
				.body(TossPaymentResponse.class));
		} catch (RestClientResponseException e) {
			log.error("toss getPayment failed: status={}, body={}", e.getStatusCode(), e.getResponseBodyAsString(), e);
			throw new ApiException(ExternalResponseCode.PG_QUERY_ERROR);
		} catch (RestClientException e) {
			log.error("toss getPayment exception", e);
			throw connectionFailureOrSelf(e, "toss getPayment connection failed");
		}
	}

	@Override
	public PgPayment confirm(PayConfirmDTO req) {
		try {
			return toPgPayment(tossRestClient.post()
				.uri("/v1/payments/confirm")
				// 같은 키로 다시 요청하면 토스가 한 번만 승인하고 같은 응답을 돌려준다
				.header("Idempotency-Key", req.getOrderId())
				.body(new PayConfirmDTO(req.getPaymentKey(), req.getOrderId(), req.getAmount()))
				.retrieve()
				.onStatus(HttpStatusCode::isError, tossError(ExternalResponseCode.PG_APPROVAL_ERROR, "confirm"))
				.body(TossPaymentResponse.class));
		} catch (RestClientException e) {
			log.error("toss confirm exception", e);
			throw connectionFailureOrSelf(e, "toss confirm connection failed");
		}
	}

	// 응답을 끝까지 받지 못했으면(연결 실패·끊김·타임아웃) PgConnectionException, 아니면(응답 해석 실패 등) 그대로
	// HttpURLConnection은 POST 응답을 본문을 읽을 때 받으므로, 끊김·타임아웃이 ResourceAccessException이 아니라
	// "응답 읽기 실패"(RestClientException)의 원인(IOException)으로 온다. JSON 해석 오류도 IOException이라 따로 뺀다
	private static RuntimeException connectionFailureOrSelf(RestClientException e, String message) {
		if (e instanceof ResourceAccessException) {
			return new PgConnectionException(message, e);
		}
		for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) {
			if (cause instanceof JsonProcessingException) {
				return e;
			}
			if (cause instanceof IOException) {
				return new PgConnectionException(message, e);
			}
		}
		return e;
	}

	// 오류 응답을 상태·토스 code·message를 담은 PgApiException으로 바꾼다. 호출하는 쪽이 code로 결과를 나눈다
	private RestClient.ResponseSpec.ErrorHandler tossError(ApiResponseCode responseCode, String api) {
		return (request, response) -> {
			String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
			log.error("toss {} error: status={}, body={}", api, response.getStatusCode(), body);
			throw new PgApiException(responseCode, response.getStatusCode(),
				errorField(body, "code"), errorField(body, "message"));
		};
	}

	// 토스 에러 응답 본문 { "code": ..., "message": ... }에서 한 항목을 꺼낸다
	private String errorField(String body, String field) {
		try {
			return objectMapper.readTree(body).path(field).asText();
		} catch (Exception e) {
			return "";
		}
	}

	// 토스 응답을 우리 값으로 바꾼다. 응답 본문이 비어 있으면 null
	private static PgPayment toPgPayment(TossPaymentResponse response) {
		if (response == null) {
			return null;
		}
		return new PgPayment(response.status(), toPaymentType(response.method()), parseApprovedAt(response.approvedAt()),
			response.failure().code(), response.failure().message());
	}

	private static PaymentType toPaymentType(String method) {
		if (method == null) {
			return PaymentType.UNKNOWN;
		}
		return switch (method.trim()) {
			case "카드" -> PaymentType.CARD;
			case "계좌이체" -> PaymentType.TRANSFER;
			case "가상계좌" -> PaymentType.VIRTUAL_ACCOUNT;
			case "간편결제" -> PaymentType.EASY_PAY;
			case "휴대폰" -> PaymentType.MOBILE_PHONE;
			case "문화상품권" -> PaymentType.CULTURE_GIFT_CERTIFICATE;
			case "도서문화상품권" -> PaymentType.BOOK_GIFT_CERTIFICATE;
			case "게임문화상품권" -> PaymentType.GAME_GIFT_CERTIFICATE;
			default -> PaymentType.UNKNOWN;
		};
	}

	// 승인 시각(예: 2026-01-03T01:23:45+09:00). 비어 있으면 null, 형식이 틀리면 지금 시각
	private static LocalDateTime parseApprovedAt(String approvedAt) {
		if (approvedAt == null || approvedAt.isBlank()) {
			return null;
		}
		try {
			return OffsetDateTime.parse(approvedAt).toLocalDateTime();
		} catch (DateTimeParseException e) {
			log.warn("Invalid approvedAt from Toss. value={}", approvedAt, e);
			return LocalDateTime.now();
		}
	}
}
