package com.commerce.order.application.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.commerce.order.domain.OrderStatus;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderResponseDTO {
	private String orderNumber;
	private LocalDateTime orderDate;
	private OrderStatus orderStatus;
	List<OrderProductResponseDTO> productDTOS;
	private int finalPrice;

	public OrderResponseDTO(String orderNumber, LocalDateTime orderDate, OrderStatus orderStatus,
		List<OrderProductResponseDTO> productDTOS, int finalPrice) {
		this.orderNumber = orderNumber;
		this.orderDate = orderDate;
		this.orderStatus = orderStatus;
		this.productDTOS = productDTOS;
		this.finalPrice = finalPrice;
	}
}
