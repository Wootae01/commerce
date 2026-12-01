package com.commerce.payment.application;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.global.domain.ApiException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.commerce.order.domain.Orders;
import com.commerce.order.domain.OrderStatus;
import com.commerce.order.domain.OrderType;
import com.commerce.payment.domain.PaymentType;
import com.commerce.cart.infra.CartProductRepository;
import com.commerce.order.domain.OrderRepository;
import com.commerce.order.application.OrderQueryService;
import com.commerce.payment.domain.Payment;
import com.commerce.payment.infra.TossPaymentResponse;
import com.commerce.payment.domain.PaymentRepository;
import com.commerce.product.application.StockService;

import com.commerce.user.domain.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 결제 결과를 DB에 반영하는 트랜잭션. 결제 시작(재고 차감), 결제 성공 반영, 결제 실패 반영을 맡는다.
 * 모두 주문을 잠그고 처리한다. 취소 쪽은 {@link CancelTxService}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentTxService {

	private final OrderRepository orderRepository;
	private final CartProductRepository cartProductRepository;
	private final PaymentRepository paymentRepository;
	private final OrderQueryService orderQueryService;
	private final StockService stockService;

	// 결제 성공 시 장바구니 삭제, 결제 일시, 상태 변경. 반영 후 주문 상태를 돌려준다
	@Transactional
	public OrderStatus applyPaymentSuccess(String orderNumber, TossPaymentResponse tossResponse) {
		Orders order = orderRepository.findByOrderNumberWithLock(orderNumber)
			.orElseThrow(() -> new ApiException(GeneralResponseCode.ORDER_NOT_FOUND));

		// 결제 수단
		PaymentType paymentType = PaymentType.fromTossMethod(tossResponse.method());

		// 결제 일시
		String approvedAtStr = tossResponse.approvedAt();

		LocalDateTime approvedAt = null;
		if (approvedAtStr != null && !approvedAtStr.isBlank()) {
			try {
				approvedAt = OffsetDateTime.parse(approvedAtStr).toLocalDateTime();
			} catch (DateTimeParseException e) {
				log.warn("Invalid approvedAt from Toss. value={}", approvedAtStr, e);
				approvedAt =LocalDateTime.now();
			}

		}

		// 이미 처리된 주문(즉시 확정·보정 스케줄러 중 먼저 반영된 쪽이 있음)이면 아무것도 하지 않는다
		if (!order.markPaid()) {
			log.warn("이미 처리된 주문입니다. orderNumber={}, status={}", orderNumber, order.getOrderStatus());
			return order.getOrderStatus();
		}
		Payment payment = paymentRepository.findByOrderId(order.getId())
			.orElseThrow(() -> new IllegalStateException("결제 진행 중인 주문에 결제 정보가 없습니다. orderNumber=" + orderNumber));
		payment.approve(paymentType, approvedAt);

		// 장바구니 삭제 - 보정 스케줄러에는 로그인 정보가 없으므로 주문자 기준으로 지운다
		if (order.getOrderType() == OrderType.CART) {
			List<Long> ids = order.getCartProductIds();
			if (!ids.isEmpty()) {
				User orderer = order.getUser();
				cartProductRepository.deleteSelectedFromUserCart(ids, orderer.getId(), orderer.getUsername());
			}
		}
		return order.getOrderStatus();
	}

	@Transactional
	public void lockAndDeductStock(String orderNumber, String paymentKey) {
		Orders order = orderRepository.findByOrderNumberWithLock(orderNumber)
			.orElseThrow(() -> new ApiException(GeneralResponseCode.ORDER_NOT_FOUND));

		order.startPayment();
		paymentRepository.save(Payment.start(order, paymentKey));
		stockService.deduct(orderQueryService.findQuantityByOptionId(order.getId()));
	}

	// 토스가 실패를 알려 주면 재고 복원 + 결제 실패(PAYMENT_FAILED) + 실패 이유 기록. 반영 후 주문 상태를 돌려준다
	// 이미 처리된 주문이면 먼저 반영한 쪽의 실패 이유를 그대로 둔다
	@Transactional
	public OrderStatus applyPaymentFailure(String orderNumber, FailureReason reason) {
		Orders order = orderRepository.findByOrderNumberWithLock(orderNumber)
			.orElseThrow(() -> new ApiException(GeneralResponseCode.ORDER_NOT_FOUND));

		if (!order.failPayment()) {
			log.warn("이미 처리된 주문입니다. orderNumber={}, status={}", orderNumber, order.getOrderStatus());
			return order.getOrderStatus();
		}

		Payment payment = paymentRepository.findByOrderId(order.getId())
			.orElseThrow(() -> new IllegalStateException("결제 진행 중인 주문에 결제 정보가 없습니다. orderNumber=" + orderNumber));
		payment.fail(reason.code(), reason.message());
		stockService.restore(orderQueryService.findQuantityByOptionId(order.getId()));
		return order.getOrderStatus();
	}
}
