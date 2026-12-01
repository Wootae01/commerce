package com.commerce.order.domain;

import java.util.List;

import com.commerce.order.domain.row.OrderCartProductRow;

/**
 * 주문-장바구니 상품 연결 저장소. 연결 테이블(order_cart_product)은 엔티티가 없어 JDBC로만 넣는다.
 * 구현은 infra의 JdbcOrderCartProductRepository다.
 */
public interface OrderCartProductRepository {

	void batchInsert(List<OrderCartProductRow> rows);
}
