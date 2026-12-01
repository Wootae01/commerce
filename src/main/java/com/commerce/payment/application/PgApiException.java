package com.commerce.payment.application;

import org.springframework.http.HttpStatusCode;

import com.commerce.global.domain.ApiResponseCode;
import com.commerce.global.domain.ApiException;

import lombok.Getter;

/**
 * PG가 에러 응답을 준 경우.
 * 응답 코드는 그대로 두고, 결과를 분류할 수 있게 토스 응답의 HTTP 상태와 에러 코드를 함께 담는다.
 */
@Getter
public class PgApiException extends ApiException {

	private final HttpStatusCode pgStatus;
	private final String pgCode; // 응답 본문의 code. 본문이 없거나 JSON이 아니면 빈 문자열
	private final String pgMessage; // 응답 본문의 message(사용자용 문장). 본문이 없거나 JSON이 아니면 빈 문자열

	public PgApiException(ApiResponseCode responseCode, HttpStatusCode pgStatus, String pgCode,
		String pgMessage) {
		super(responseCode);
		this.pgStatus = pgStatus;
		this.pgCode = pgCode;
		this.pgMessage = pgMessage;
	}

	// 사용자에게 보여줄 문장. 토스가 준 문장(거절 사유)이 있으면 그것, 없으면 응답 코드의 기본 문장
	@Override
	public String userMessage() {
		return pgMessage == null || pgMessage.isBlank() ? getMessage() : pgMessage;
	}

	public boolean isServerError() {
		return pgStatus.is5xxServerError();
	}

	// 승인 여부를 알 수 없는 응답. 401은 멱등키에 저장되지 않고(#10), 429·5xx는 토스 쪽 상황이라 결제 조회로 확인한다
	// ALREADY_PROCESSED_PAYMENT는 거절이 아니라 이미 처리됐다는 뜻이라, 취소하지 않고 조회로 실제 상태를 확인한다(#34)
	public boolean isResultUnknown() {
		int status = pgStatus.value();
		return status == 401 || status == 429 || pgStatus.is5xxServerError()
			|| "ALREADY_PROCESSED_PAYMENT".equals(pgCode);
	}

	// 취소 요청에 대한 응답. 토스에서는 이미 환불됐다(토스 관리자 화면에서 먼저 취소, 멱등키 만료 뒤 재요청 등)
	public boolean isAlreadyCanceled() {
		return "ALREADY_CANCELED_PAYMENT".equals(pgCode) || "ALREADY_REFUND_PAYMENT".equals(pgCode);
	}

	// 같은 멱등키의 이전 요청을 토스가 아직 처리 중
	public boolean isIdempotentRequestProcessing() {
		return pgStatus.value() == 409 && "IDEMPOTENT_REQUEST_PROCESSING".equals(pgCode);
	}
}
