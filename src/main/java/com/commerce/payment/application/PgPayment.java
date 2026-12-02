package com.commerce.payment.application;

import java.time.LocalDateTime;

import com.commerce.payment.domain.PaymentType;

/**
 * PG가 알려 준 결제 하나. PG 응답을 우리 값으로 바꿔 담는다.
 * @param status      결제 상태
 * @param rawStatus   PG가 준 상태 그대로. 로그에만 쓴다
 * @param paymentType 결제 수단. PG가 주지 않았거나 모르는 값이면 UNKNOWN
 * @param approvedAt  승인 시각. 승인 전이거나 PG가 주지 않았으면 null
 * @param failure     실패 이유. status가 FAILED일 때만 있다
 * @param orderNumber 이 결제의 주문번호. PG가 주지 않았으면 null
 * @param amount      결제 금액. PG가 주지 않았거나 읽지 못했으면 null
 */
public record PgPayment(PgStatus status, String rawStatus, PaymentType paymentType, LocalDateTime approvedAt,
						FailureReason failure, String orderNumber, Integer amount) {
}
