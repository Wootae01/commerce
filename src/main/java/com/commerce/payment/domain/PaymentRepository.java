package com.commerce.payment.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 결제 저장소. 구현은 infra의 Spring Data 인터페이스(JpaPaymentRepository)다.
 */
public interface PaymentRepository {

	Payment save(Payment payment);

	// 결제를 시작하지 않은 주문이면 비어 있다
	Optional<Payment> findByOrderId(Long orderId);

	List<Payment> findByOrderIdIn(Collection<Long> orderIds);
}
