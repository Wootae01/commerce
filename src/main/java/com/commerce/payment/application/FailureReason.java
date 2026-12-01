package com.commerce.payment.application;

import com.commerce.global.domain.GeneralResponseCode;

/**
 * 결제 실패 이유. 주문이 결제 실패가 될 때 Payment에 남긴다.
 * @param code 토스 에러 코드 또는 결제 조회 상태(ABORTED 등). 모르면 null. 사용자에게는 보여주지 않는다
 * @param message 사용자에게 보여줄 문장
 */
public record FailureReason(String code, String message) {

	// 토스 거절 응답의 code·message. 본문을 해석하지 못해 비어 있으면 code는 null, message는 기본 문장
	public static FailureReason ofTossError(String code, String message) {
		return new FailureReason(
			isBlank(code) ? null : code,
			isBlank(message) ? GeneralResponseCode.PAYMENT_FAILED.getMessage() : message);
	}

	// 결제 조회로 실패를 확정한 경우(ABORTED·EXPIRED·CANCELED). 결제 객체의 failure code·message를 따로 본다.
	// code가 비면 조회 상태를, message가 비면 우리 문장을 남긴다. 한쪽이 비어도 다른 쪽의 토스 값은 버리지 않는다
	public static FailureReason ofQueriedPayment(String status, String failureCode, String failureMessage) {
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
}
