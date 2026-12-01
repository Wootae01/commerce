package com.commerce.payment.application;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.commerce.order.application.PaymentInfoReader;
import com.commerce.payment.domain.Payment;
import com.commerce.payment.domain.PaymentType;
import com.commerce.payment.domain.PaymentRepository;

import lombok.RequiredArgsConstructor;

// 주문 화면에 보여 줄 결제 정보를 주문 쪽에 넘긴다. 결제 수단은 화면에 보일 글자로 바꿔서 넘긴다
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentInfoReaderImpl implements PaymentInfoReader {

	// 결제를 시도하지 않은 주문(Payment가 없음)
	private static final PaymentInfo NOT_PAID = new PaymentInfo(PaymentType.textOf(null), null);

	private final PaymentRepository paymentRepository;

	@Override
	public PaymentInfo findByOrderId(Long orderId) {
		return paymentRepository.findByOrderId(orderId)
			.map(PaymentInfoReaderImpl::toPaymentInfo)
			.orElse(NOT_PAID);
	}

	@Override
	public Map<Long, PaymentInfo> findByOrderIds(Collection<Long> orderIds) {
		Map<Long, PaymentInfo> result = new HashMap<>();
		if (orderIds.isEmpty()) {
			return result;
		}
		for (Payment payment : paymentRepository.findByOrderIdIn(orderIds)) {
			result.put(payment.getOrder().getId(), toPaymentInfo(payment));
		}
		orderIds.forEach(orderId -> result.putIfAbsent(orderId, NOT_PAID));
		return result;
	}

	private static PaymentInfo toPaymentInfo(Payment payment) {
		return new PaymentInfo(PaymentType.textOf(payment.getPaymentType()), payment.getFailureMessage());
	}
}
