package com.commerce.product.infra;

import java.util.Map;

// Spring Data fragment. 구현은 ProductOptionStockUpdateImpl(JDBC)
public interface ProductOptionStockUpdate {

	int updateOptionStock(Map<Long, Integer> qtyByOptionId, boolean isIncrease);
}
