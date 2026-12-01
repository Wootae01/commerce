package com.commerce.product.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 상품 옵션 저장소. 구현은 infra의 Spring Data 인터페이스(JpaProductOptionRepository)이고,
 * updateOptionStock은 JDBC fragment(ProductOptionStockUpdateImpl)가 맡는다.
 */
public interface ProductOptionRepository {

	Optional<ProductOption> findById(Long id);

	// 판매 중인 옵션만 조회 (상품 상세)
	List<ProductOption> findByProductId(Long productId);

	/**
	 * 옵션별 재고를 한 번에 늘리거나 줄인다. 데드락을 막으려고 option id 오름차순으로 락을 잡는다.
	 * 줄일 때 하나라도 부족하면 PRODUCT_OUT_OF_STOCK. 트랜잭션 안에서 불러야 한다.
	 * @return 바뀐 옵션 행 수
	 */
	int updateOptionStock(Map<Long, Integer> qtyByOptionId, boolean isIncrease);
}
