package com.commerce.order.application.dto;

import java.time.LocalDateTime;

import com.commerce.order.domain.OrderStatus;
import com.commerce.order.application.row.AdminOrderRow;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
public class AdminOrderListResponseDTO {
	private Long id;
	private String orderNumber;
	private LocalDateTime orderDate;
	private String buyerName;
	private String paymentType;
	private String orderPhone;
	private int finalPrice;
	private OrderStatus orderStatus;

	// paymentMethod: 화면에 보일 결제 수단("카드", 결제 전이면 "기타")
	public static AdminOrderListResponseDTO from(AdminOrderRow row, String paymentMethod) {
		return AdminOrderListResponseDTO.builder()
			.id(row.orderId())
			.buyerName(row.buyerName())
			.orderPhone(row.receiverPhone())
			.paymentType(paymentMethod)
			.orderDate(row.orderDate())
			.orderNumber(row.orderNumber())
			.orderStatus(row.orderStatus())
			.finalPrice(row.finalPrice())
			.build();
	}
}
