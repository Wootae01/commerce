package com.commerce.order.application.row;

import java.time.LocalDateTime;

import com.commerce.order.domain.OrderStatus;

// 관리자 주문 목록 한 줄. 주문·주문자를 쿼리 한 번으로 읽는다. 결제 수단은 결제 쪽에서 따로 받는다
public record AdminOrderRow(
	Long orderId,
	String orderNumber,
	LocalDateTime orderDate,
	String buyerName,
	String receiverPhone,
	int finalPrice,
	OrderStatus orderStatus
) {
}
