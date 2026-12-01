package com.commerce.order.domain;

import java.util.List;

import com.commerce.order.domain.row.OrderProductRow;

/**
 * 주문 상품 저장소. 구현은 infra의 Spring Data 인터페이스(JpaOrderProductRepository)이고,
 * batchInsert는 JDBC fragment(OrderProductBatchInsertImpl)가 맡는다.
 */
public interface OrderProductRepository {

	// 주문 상품을 JDBC batch로 넣는다. 데드락을 막으려고 optionId 오름차순으로 넣는다(구현 참고)
	void batchInsert(List<OrderProductRow> rows);

	List<OrderProduct> findOrderProductByOrderIdWithProduct(Long orderId);
}
