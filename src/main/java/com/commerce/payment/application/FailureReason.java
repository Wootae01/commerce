package com.commerce.payment.application;

import com.commerce.global.domain.GeneralResponseCode;

/**
 * 결제 실패 이유. 주문이 결제 실패가 될 때 Payment에 남긴다.
 * @param code PG 에러 코드 또는 결제 조회 상태(ABORTED 등). 모르면 null. 사용자에게는 보여주지 않는다
 * @param message 사용자에게 보여줄 문장
 */
public record FailureReason(String code, String message) {

	// PG 거절 응답의 code·message. 본문을 해석하지 못해 비어 있으면 code는 null, message는 기본 문장
	public static FailureReason ofPgError(String code, String message) {
		return new FailureReason(
			isBlank(code) ? null : code,
			isBlank(message) ? GeneralResponseCode.PAYMENT_FAILED.getMessage() : message);
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}
}
