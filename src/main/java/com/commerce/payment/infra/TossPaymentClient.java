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
import com.commerce.payment.application.FailureReason;
import com.commerce.payment.application.PgPayment;
import com.commerce.payment.application.PgStatus;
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
				.onStatus(HttpStatusCode::isError, tossError(ExternalResponseCode.PG_CANCEL_ERROR, Operation.CANCEL))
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
			return toPgPayment(requireBody(tossRestClient.get()
				.uri("/v1/payments/{paymentKey}", paymentKey)
				.retrieve()
				.body(TossPaymentResponse.class), "getPayment"));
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
			return toPgPayment(requireBody(tossRestClient.post()
				.uri("/v1/payments/confirm")
				// 같은 키로 다시 요청하면 토스가 한 번만 승인하고 같은 응답을 돌려준다
				.header("Idempotency-Key", req.getOrderId())
				.body(new PayConfirmDTO(req.getPaymentKey(), req.getOrderId(), req.getAmount()))
				.retrieve()
				.onStatus(HttpStatusCode::isError, tossError(ExternalResponseCode.PG_APPROVAL_ERROR, Operation.CONFIRM))
				.body(TossPaymentResponse.class), "confirm"));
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

	private enum Operation { CONFIRM, CANCEL }

	// 오류 응답을 우리 분류(Kind)를 담은 PgApiException으로 바꾼다
	private RestClient.ResponseSpec.ErrorHandler tossError(ApiResponseCode responseCode, Operation operation) {
		return (request, response) -> {
			String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
			HttpStatusCode status = response.getStatusCode();
			log.error("toss {} error: status={}, body={}", operation, status, body);
			String code = errorField(body, "code");
			throw new PgApiException(responseCode, classify(operation, status, code), status.is5xxServerError(),
				code, errorField(body, "message"));
		};
	}

	/**
	 * 토스 오류 응답의 분류. 같은 응답도 승인·취소에서 다르게 본다.
	 * <pre>
	 * 승인  409 IDEMPOTENT_REQUEST_PROCESSING                     PROCESSING
	 *       401·429·5xx, ALREADY_PROCESSED_PAYMENT                RESULT_UNKNOWN
	 *       그 외                                                  REJECTED
	 * 취소  401·429·5xx, 409 IDEMPOTENT_REQUEST_PROCESSING        RESULT_UNKNOWN
	 *       ALREADY_CANCELED_PAYMENT·ALREADY_REFUND_PAYMENT       ALREADY_CANCELED
	 *       그 외(ALREADY_PROCESSED_PAYMENT 포함)                  REJECTED
	 * </pre>
	 * 401은 멱등키에 저장되지 않고(#10), 429·5xx는 토스 쪽 상황이라 결과를 모른다.
	 * 승인의 ALREADY_PROCESSED_PAYMENT는 거절이 아니라 이미 처리됐다는 뜻이라 조회로 실제 상태를 확인한다(#34).
	 * 취소의 ALREADY_CANCELED는 토스 관리자 화면에서 먼저 취소했거나 멱등키 만료 뒤 다시 요청한 경우다.
	 */
	private static PgApiException.Kind classify(Operation operation, HttpStatusCode status, String code) {
		int value = status.value();
		boolean resultUnknownStatus = value == 401 || value == 429 || status.is5xxServerError();
		boolean processing = value == 409 && "IDEMPOTENT_REQUEST_PROCESSING".equals(code);
		return switch (operation) {
			case CONFIRM -> {
				if (processing) {
					yield PgApiException.Kind.PROCESSING;
				}
				if (resultUnknownStatus || "ALREADY_PROCESSED_PAYMENT".equals(code)) {
					yield PgApiException.Kind.RESULT_UNKNOWN;
				}
				yield PgApiException.Kind.REJECTED;
			}
			case CANCEL -> {
				if (resultUnknownStatus || processing) {
					yield PgApiException.Kind.RESULT_UNKNOWN;
				}
				if ("ALREADY_CANCELED_PAYMENT".equals(code) || "ALREADY_REFUND_PAYMENT".equals(code)) {
					yield PgApiException.Kind.ALREADY_CANCELED;
				}
				yield PgApiException.Kind.REJECTED;
			}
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

	// 승인·조회 응답 본문이 비어 있으면 결과를 알 수 없으므로, 응답 해석 실패처럼 예외를 던진다.
	// 승인은 결과 모름으로 보고 결제 조회로, 조회는 조회 실패로 보고 PENDING으로 간다.
	// 취소 응답은 쓰지 않으므로 확인하지 않는다(예외를 던지면 토스는 취소했는데 우리가 취소를 되돌린다)
	private static TossPaymentResponse requireBody(TossPaymentResponse response, String operation) {
		if (response == null) {
			throw new IllegalStateException("toss " + operation + " response body is empty");
		}
		return response;
	}

	// 토스 응답을 우리 값으로 바꾼다. 응답 본문이 비어 있으면 null(취소)
	private static PgPayment toPgPayment(TossPaymentResponse response) {
		if (response == null) {
			return null;
		}
		PgStatus status = toPgStatus(response.status());
		FailureReason failure = status == PgStatus.FAILED
			? toFailureReason(response.status(), response.failure().code(), response.failure().message())
			: null;
		return new PgPayment(status, response.status(), toPaymentType(response.method()),
			parseApprovedAt(response.approvedAt()), failure, response.orderId(), parseAmount(response.totalAmount()));
	}

	// 결제 금액. 비어 있거나 정수가 아니면 null(이 주문의 결제인지 확인할 수 없다)
	private static Integer parseAmount(String amount) {
		if (isBlank(amount)) {
			return null;
		}
		try {
			return Integer.valueOf(amount.trim());
		} catch (NumberFormatException e) {
			log.warn("Invalid totalAmount from Toss. value={}", amount);
			return null;
		}
	}

	// 토스 결제 상태. WAITING_FOR_DEPOSIT(가상계좌, 미지원) 등 그 밖의 상태는 UNKNOWN
	private static PgStatus toPgStatus(String status) {
		return switch (status) {
			case "DONE" -> PgStatus.APPROVED;
			case "ABORTED", "EXPIRED", "CANCELED" -> PgStatus.FAILED;
			case "READY", "IN_PROGRESS" -> PgStatus.IN_PROGRESS;
			default -> PgStatus.UNKNOWN;
		};
	}

	// 결제 조회로 실패를 확정한 경우(ABORTED·EXPIRED·CANCELED). 결제 객체의 failure code·message를 따로 본다.
	// code가 비면 조회 상태를, message가 비면 우리 문장을 남긴다. 한쪽이 비어도 다른 쪽의 토스 값은 버리지 않는다
	private static FailureReason toFailureReason(String status, String failureCode, String failureMessage) {
		return new FailureReason(
			isBlank(failureCode) ? status : failureCode,
			isBlank(failureMessage) ? messageOfStatus(status) : failureMessage);
	}

	private static String messageOfStatus(String status) {
		return switch (status) {
			case "EXPIRED" -> "결제 시간이 만료되었습니다.";
			case "CANCELED" -> "결제가 취소되었습니다.";
			default -> "결제가 승인되지 않았습니다.";
		};
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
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
