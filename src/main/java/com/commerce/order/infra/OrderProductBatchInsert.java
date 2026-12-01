package com.commerce.order.infra;

import java.util.List;

import com.commerce.order.domain.row.OrderProductRow;

/**
 * Spring Data fragment. JpaOrderProductRepository가 상속하면 batchInsert 호출이 같은 이름 + Impl 클래스
 * (OrderProductBatchInsertImpl)로 간다. domain OrderProductRepository에 같은 시그니처가 있어 domain 타입으로 불러도 여기로 온다.
 */
public interface OrderProductBatchInsert {

	void batchInsert(List<OrderProductRow> rows);
}
