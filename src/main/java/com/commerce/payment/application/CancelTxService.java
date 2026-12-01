package com.commerce.payment.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.order.domain.OrderStatus;
import com.commerce.global.domain.ApiException;
import com.commerce.order.domain.Orders;
import com.commerce.order.domain.OrderRepository;
import com.commerce.order.application.OrderQueryService;
import com.commerce.payment.domain.Payment;
import com.commerce.payment.domain.PaymentRepository;
import com.commerce.product.application.StockService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 취소 결과를 DB에 반영하는 트랜잭션. 취소 시작, 취소 완료 반영, PG 취소 실패 시 되돌리기를 맡는다.
 * 모두 주문을 잠그고 처리한다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CancelTxService {

	private final OrderRepository orderRepository;
	private final PaymentRepository paymentRepository;
	private final OrderQueryService orderQueryService;
	private final StockService stockService;

	// 취소 시작: 주문 잠금 + CANCEL_REQUESTED 전이 (동시 취소 요청 방지)
	@Transactional
	public String beginCancel(Long orderId) {
		Orders order = orderRepository.findByIdWithLock(orderId)
			.orElseThrow(() -> new ApiException(GeneralResponseCode.ORDER_NOT_FOUND));

		order.requestCancel();
		// 결제를 시도하지 않은 주문(READY)에는 결제가 없다
		return paymentRepository.findByOrderId(orderId)
			.map(Payment::getPaymentKey)
			.orElse(null);
	}

	// 취소 완료: 상태 변경 + 선택적 재고 복원. 반영 후 주문 상태를 돌려준다
	// 이미 처리된 주문(사용자 요청·보정 스케줄러 중 먼저 반영된 쪽이 있음)이면 아무것도 하지 않는다
	@Transactional
	public OrderStatus applyCancelSuccess(Long orderId, boolean restoreStock) {
		Orders order = orderRepository.findByIdWithLock(orderId)
			.orElseThrow(() -> new ApiException(GeneralResponseCode.ORDER_NOT_FOUND));

		if (!order.completeCancel()) {
			log.warn("이미 처리된 주문입니다. orderNumber={}, status={}", order.getOrderNumber(), order.getOrderStatus());
			return order.getOrderStatus();
		}
		if (restoreStock) {
			stockService.restore(orderQueryService.findQuantityByOptionId(orderId));
		}
		return order.getOrderStatus();
	}

	// PG 취소 실패 시 상태 복원
	@Transactional
	public void revertCancelRequest(Long orderId) {
		Orders order = orderRepository.findByIdWithLock(orderId)
			.orElseThrow(() -> new ApiException(GeneralResponseCode.ORDER_NOT_FOUND));

		order.revertCancel();
	}
}
