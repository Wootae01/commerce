package com.commerce.payment.infra;

import org.springframework.data.jpa.repository.JpaRepository;

import com.commerce.payment.domain.Payment;
import com.commerce.payment.domain.PaymentRepository;

// domain PaymentRepository의 구현. findByOrderId·findByOrderIdIn은 메서드 이름으로 쿼리를 만든다
public interface JpaPaymentRepository extends JpaRepository<Payment, Long>, PaymentRepository {

	// JpaRepository와 domain에 같은 메서드가 있어 Jpa 타입으로 부르면 모호하다. 여기서 하나로 합친다
	@Override
	Payment save(Payment payment);
}
