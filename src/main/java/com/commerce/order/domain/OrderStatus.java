package com.commerce.order.domain;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum OrderStatus {
	READY("결제 준비"),
	PAYMENT_PENDING("결제 진행중"),
	PAYMENT_FAILED("결제 실패"),
	PAID("결제완료"),
	PREPARING("배송준비"),
	SHIPPING("배송중"),
	CANCEL_REQUESTED("취소 처리 중"),
	CANCELED("취소완료"),
	DELIVERED("배송완료");

	// 판매로 치는 상태: 결제가 끝났고 취소되지 않은 주문. 판매량(인기 상품, 판매량순 검색)은 이 상태의 주문만 센다
	public static final Set<OrderStatus> SOLD = Collections.unmodifiableSet(EnumSet.of(PAID, PREPARING, SHIPPING, DELIVERED));

	private final String text;

	OrderStatus(String text) {
		this.text = text;
	}

	public String getText() {
		return text;
	}
}
