package com.commerce.product.infra;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;

import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.global.domain.ApiException;

import lombok.RequiredArgsConstructor;

// ProductOptionStockUpdate fragment의 JDBC 구현. JpaProductOptionRepository가 이 클래스로 위임한다
@RequiredArgsConstructor
public class ProductOptionStockUpdateImpl implements ProductOptionStockUpdate {

	private final JdbcTemplate jdbcTemplate;


	/**
	 * UPDATE product_option o
	 * JOIN (
	 *   SELECT ? AS option_id, ? AS qty
	 *   UNION ALL SELECT ?, ?
	 *   ...
	 * ) t ON o.id = t.option_id
	 * SET o.stock = o.stock - t.qty
	 *
	 * 재고는 옵션에만 있다.
	 * 데드락을 막기 위해 option id 오름차순으로 락을 잡는다.
	 *
	 * 반드시 transactional 안에서 사용할 것.
	 */
	@Override
	public int updateOptionStock(Map<Long, Integer> qtyByOptionId, boolean isIncrease) {

		if (qtyByOptionId == null || qtyByOptionId.isEmpty()) return 0;

		List<Long> optionIds = qtyByOptionId.keySet().stream().sorted().distinct().toList();

		// qty 검증
		for (Long id : optionIds) {
			Integer qty = qtyByOptionId.get(id);
			if (qty == null || qty <= 0) {
				throw new IllegalArgumentException("invalid qty: optionId=" + id + ", qty=" + qty);
			}
		}

		StringBuilder sql = new StringBuilder();
		sql.append("update product_option o join (");

		List<Object> params = new ArrayList<>();

		boolean first = true;
		for (Long optionId : optionIds) {
			int qty = qtyByOptionId.get(optionId);

			if (first) {
				sql.append("select ? as option_id, ? as qty ");
				first = false;
			} else {
				sql.append("union all select ?, ? ");
			}

			params.add(optionId);
			params.add(qty);
		}

		sql.append(") t on o.id = t.option_id ");

		if (isIncrease) {
			sql.append("set o.stock = o.stock + t.qty");
			// 증가면 부족 조건 없음
		} else {
			sql.append("set o.stock = o.stock - t.qty ");
			sql.append("where o.stock >= t.qty");
		}

		int updated = jdbcTemplate.update(sql.toString(), params.toArray());

		if (!isIncrease && updated != optionIds.size()) {
			throw new ApiException(GeneralResponseCode.PRODUCT_OUT_OF_STOCK);

		}
		return updated;
	}
}
