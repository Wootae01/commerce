package com.commerce.order.domain.row;

public record OrderProductRow(
	Long orderId,
	Long productId,
	Long optionId,
	int price,
	int quantity
) {}
