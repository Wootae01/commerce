package com.commerce.order.application;

import java.util.Collection;
import java.util.Map;

/**
 * 주문 화면(주문 상세, 관리자 주문 목록)에 보여 줄 결제 정보를 읽는다. 구현은 payment 모듈에 있다.
 * 주문 쪽이 결제 엔티티·저장소·결제 수단 타입을 몰라도 되게 하려고 둔다(order → payment 의존을 끊는다).
 */
public interface PaymentInfoReader {

	// 결제를 시도하지 않은 주문(READY)이어도 비어 있지 않다. 결제 수단은 '기타', 실패 이유는 없음
	PaymentInfo findByOrderId(Long orderId);

	// 넘긴 주문 id마다 하나씩 돌려준다. 결제를 시도하지 않은 주문도 빠지지 않는다
	Map<Long, PaymentInfo> findByOrderIds(Collection<Long> orderIds);

	/**
	 * @param paymentMethod  화면에 보일 결제 수단("카드" 등). 승인 전이거나 결제를 시도하지 않았으면 "기타"
	 * @param failureMessage 결제 실패 이유. 결제 실패한 주문이 아니면 null
	 */
	record PaymentInfo(String paymentMethod, String failureMessage) {
	}
}
