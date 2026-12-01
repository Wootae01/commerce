package com.commerce.product.application;

import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.commerce.product.domain.ProductOptionRepository;

import lombok.RequiredArgsConstructor;

/**
 * 재고 차감·복원. 재고는 옵션에 있다.
 * 주문을 모르고 옵션별 수량만 받는다. 결제·취소 트랜잭션이 주문을 잠근 상태에서 부르므로 그 트랜잭션 안에서만 돈다.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class StockService {

	private final ProductOptionRepository productOptionRepository;

	// @param quantityByOptionId 옵션 id → 수량
	public void deduct(Map<Long, Integer> quantityByOptionId) {
		productOptionRepository.updateOptionStock(quantityByOptionId, false);
	}

	// @param quantityByOptionId 옵션 id → 수량
	public void restore(Map<Long, Integer> quantityByOptionId) {
		productOptionRepository.updateOptionStock(quantityByOptionId, true);
	}
}
