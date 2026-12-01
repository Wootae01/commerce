package com.commerce.order.application;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.commerce.cart.domain.CartProduct;
import com.commerce.product.domain.ProductOption;
import com.commerce.order.domain.OrderProduct;
import com.commerce.order.domain.Orders;
import com.commerce.order.application.PaymentInfoReader.PaymentInfo;
import com.commerce.product.domain.Product;
import com.commerce.user.domain.User;
import com.commerce.global.domain.PaymentType;
import com.commerce.product.application.ProductImageUtil;

import lombok.RequiredArgsConstructor;
import com.commerce.order.application.dto.OrderDetailResponseDTO;
import com.commerce.order.application.dto.OrderItemDTO;
import com.commerce.order.application.dto.OrderPrepareResponseDTO;
import com.commerce.order.application.dto.OrderPriceDTO;

@Component
@RequiredArgsConstructor
public class OrderMapper {

	private final ProductImageUtil productImageUtil;

	@Value("${app.base-url}")
	private String baseUrl;

	public OrderPrepareResponseDTO toOrderPrepareResponseDTO(Orders order) {
		return OrderPrepareResponseDTO.builder()
				.orderId(order.getOrderNumber())
				.amount(order.getFinalPrice())
				.customerName(order.getReceiverName())
				.customerMobilePhone(order.getReceiverPhone())
				.orderName(order.getOrderName())
				.successUrl(baseUrl + "/pay/loading")
				.failUrl(baseUrl + "/pay/fail")
				.build();
	}

	public OrderItemDTO toOrderItemDTOFromCart(Product product, int quantity, ProductOption option) {
		int unitPrice = option.getUnitPrice();

		return OrderItemDTO.builder()
			.id(product.getId())
			.quantity(quantity)
			.unitPrice(unitPrice)
			.lineTotal(quantity * unitPrice)
			.mainImageUrl(productImageUtil.getMainImageUrl(product))
			.name(product.getName())
			.optionName(option.getName())
			.build();
	}

	public List<OrderItemDTO> toOrderItemDTOFromCart(List<CartProduct> cartProducts) {

		List<OrderItemDTO> list = new ArrayList<>();
		for (CartProduct cartProduct : cartProducts) {
			list.add(toOrderItemDTOFromCart(cartProduct));
		}
		return list;
	}

	public OrderItemDTO toOrderItemDTOFromCart(CartProduct cartProduct) {
		Product product = cartProduct.getProduct();
		ProductOption option = cartProduct.getProductOption();
		int unitPrice = cartProduct.getUnitPrice();
		String mainImageUrl = productImageUtil.getMainImageUrl(product);

		return OrderItemDTO.builder()
			.id(cartProduct.getId())
			.quantity(cartProduct.getQuantity())
			.unitPrice(unitPrice)
			.lineTotal(unitPrice * cartProduct.getQuantity())
			.mainImageUrl(mainImageUrl)
			.name(product.getName())
			.optionName(option.getName())
			.build();
	}

	public OrderItemDTO toOrderItemDTOFromOrder(OrderProduct orderProduct) {
		Product product = orderProduct.getProduct();
		String mainImageUrl = productImageUtil.getMainImageUrl(product);


		return OrderItemDTO.builder()
			.id(product.getId())
			.quantity(orderProduct.getQuantity())
			.unitPrice(orderProduct.getPrice())
			.lineTotal(orderProduct.getLineTotal())
			.mainImageUrl(mainImageUrl)
			.name(product.getName())
			.build();
	}

	public List<OrderItemDTO> toOrderItemDTOFromOrder(List<OrderProduct> orderProducts) {

		List<OrderItemDTO> list = new ArrayList<>();
		for (OrderProduct orderProduct : orderProducts) {
			list.add(toOrderItemDTOFromOrder(orderProduct));
		}

		return list;
	}

	// paymentInfo는 결제를 시도하지 않은 주문이면 null. 결제 수단은 승인돼야, 실패 이유는 결제 실패해야 채워진다
	public OrderDetailResponseDTO toOrderDetailResponseDTO(Orders order, PaymentInfo paymentInfo, User user) {
		return OrderDetailResponseDTO.builder()
			.orderNumber(order.getOrderNumber())
			.orderDate(order.getCreatedAt())
			.ordererInfo(OrderDetailResponseDTO.OrdererInfo.builder()
				.name(user.getName())
				.email(user.getEmail())
				.phone(user.getPhone())
				.build()
			)
			.shippingInfo(OrderDetailResponseDTO.ShippingInfo.builder()
				.receiverName(order.getReceiverName())
				.receiverPhone(order.getReceiverPhone())
				.address(order.getReceiverAddress())
				.addressDetail(order.getOrderAddressDetail())
				.requestMessage(order.getRequestNote())
				.build()
			)
			.orderItems(toOrderItemDTOFromOrder(order.getOrderProducts()))
			.orderPrice(OrderPriceDTO.of(order.getProductsTotal(), order.getAmount()))
			.paymentInfo(OrderDetailResponseDTO.PaymentInfo.builder()
				.paymentMethod(PaymentType.textOf(paymentInfo == null ? null : paymentInfo.paymentType()))
				.orderStatus(order.getOrderStatus().getText())
				.failureMessage(paymentInfo == null ? null : paymentInfo.failureMessage())
				.build())
			.build();
	}
}
