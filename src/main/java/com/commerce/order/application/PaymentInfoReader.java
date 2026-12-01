package com.commerce.order.application;

import java.util.Optional;

import com.commerce.global.domain.PaymentType;

/**
 * 주문 상세에 보여 줄 결제 정보를 읽는다. 구현은 payment 모듈에 있다.
 * 주문 쪽이 결제 엔티티·저장소를 몰라도 되게 하려고 둔다(order → payment 의존을 끊는다).
 */
public interface PaymentInfoReader {

	// 결제를 시도하지 않은 주문(READY)이면 비어 있다
	Optional<PaymentInfo> findByOrderId(Long orderId);

	/**
	 * @param paymentType    결제 수단. 승인돼야 채워진다
	 * @param failureMessage 결제 실패 이유. 결제 실패한 주문이 아니면 null
	 */
	record PaymentInfo(PaymentType paymentType, String failureMessage) {
	}
}
