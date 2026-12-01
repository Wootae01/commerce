package com.commerce.order.application.row;

public record OrderItemRow(
	Long orderId,
	Long productId,
	String productName,
	String optionName,
	int quantity,
	int price
) {}
