package com.commerce.payment.application;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.commerce.order.application.PaymentInfoReader;
import com.commerce.payment.infra.PaymentRepository;

import lombok.RequiredArgsConstructor;

// 주문 상세에 보여 줄 결제 정보를 주문 쪽에 넘긴다
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentInfoReaderImpl implements PaymentInfoReader {

	private final PaymentRepository paymentRepository;

	@Override
	public Optional<PaymentInfo> findByOrderId(Long orderId) {
		return paymentRepository.findByOrderId(orderId)
			.map(payment -> new PaymentInfo(payment.getPaymentType(), payment.getFailureMessage()));
	}
}
