package com.commerce.payment.application;

import com.commerce.order.domain.OrderStatus;

/**
 * 취소 요청 결과.
 * @param status 반영 후 주문 상태(CANCELED / CANCEL_REQUESTED)
 * @param pgUnreachable 취소 요청이 네트워크 오류·5xx로 끝나 PG와 통신하지 못했는지. 보정 스케줄러가 PG 장애를 판단하는 데 쓴다
 */
public record CancelResult(OrderStatus status, boolean pgUnreachable) {
}
