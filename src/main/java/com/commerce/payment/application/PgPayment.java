package com.commerce.payment.application;

import java.time.LocalDateTime;

import com.commerce.payment.domain.PaymentType;

/**
 * PG가 알려 준 결제 하나. 결제 수단·승인 시각은 PG 응답을 우리 값으로 바꿔 담는다.
 * @param status         PG의 결제 상태
 * @param paymentType    결제 수단. PG가 주지 않았거나 모르는 값이면 UNKNOWN
 * @param approvedAt     승인 시각. 승인 전이거나 PG가 주지 않았으면 null
 * @param failureCode    결제 실패 코드. 실패가 아니면 null
 * @param failureMessage 결제 실패 문장. 실패가 아니면 null
 */
public record PgPayment(String status, PaymentType paymentType, LocalDateTime approvedAt, String failureCode,
						String failureMessage) {
}
