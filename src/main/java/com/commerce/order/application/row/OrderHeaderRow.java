package com.commerce.order.application.row;

import java.time.LocalDateTime;

import com.commerce.order.domain.OrderStatus;

public record OrderHeaderRow(
	Long orderId,
	String orderNumber,
	LocalDateTime orderDate,
	OrderStatus orderStatus,
	int finalPrice
) {}
