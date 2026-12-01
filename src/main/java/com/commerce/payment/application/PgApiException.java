package com.commerce.payment.application;

import com.commerce.global.domain.ApiException;
import com.commerce.global.domain.ApiResponseCode;

import lombok.Getter;

/**
 * PG가 에러 응답을 준 경우. 어떻게 처리할지 고를 수 있게 PG 응답을 우리 분류(Kind)로 바꿔 담는다.
 * 분류는 구현(infra)이 요청 종류(승인·취소)에 맞춰 정한다. 같은 PG 응답도 요청에 따라 분류가 다를 수 있다.
 */
@Getter
public class PgApiException extends ApiException {

	public enum Kind {
		REJECTED,         // PG가 거절·불가를 확실히 알려 줌
		RESULT_UNKNOWN,   // 처리됐는지 알 수 없음. 결과를 확인하거나 같은 키로 다시 요청해야 한다
		PROCESSING,       // 승인: 같은 멱등키의 이전 요청을 PG가 아직 처리 중
		ALREADY_CANCELED  // 취소: PG에서는 이미 취소·환불됨
	}

	private final Kind kind;
	private final boolean unreachable; // PG 서버 오류(5xx). 통신하지 못한 것으로 보고 같은 키로 다시 요청할 수 있다
	private final String pgCode;       // PG 에러 코드. 본문이 없거나 해석하지 못하면 빈 문자열
	private final String pgMessage;    // PG가 준 사용자용 문장. 본문이 없거나 해석하지 못하면 빈 문자열

	public PgApiException(ApiResponseCode responseCode, Kind kind, boolean unreachable, String pgCode,
		String pgMessage) {
		super(responseCode);
		this.kind = kind;
		this.unreachable = unreachable;
		this.pgCode = pgCode;
		this.pgMessage = pgMessage;
	}

	// 사용자에게 보여줄 문장. PG가 준 문장(거절 사유)이 있으면 그것, 없으면 응답 코드의 기본 문장
	@Override
	public String userMessage() {
		return pgMessage == null || pgMessage.isBlank() ? getMessage() : pgMessage;
	}
}
