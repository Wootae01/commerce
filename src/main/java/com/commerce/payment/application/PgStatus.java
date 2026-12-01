package com.commerce.payment.application;

/**
 * PG가 알려 준 결제 상태를 우리 분류로 바꾼 것. PG별 상태 이름은 구현(infra)만 안다.
 */
public enum PgStatus {
	APPROVED,     // 승인 완료
	FAILED,       // 승인되지 않고 끝남(중단·만료·취소). 실패 이유가 함께 온다
	IN_PROGRESS,  // 아직 처리 중
	UNKNOWN       // 우리가 다루지 않는 상태(가상계좌 입금 대기 등). 사람이 확인해야 한다
}
