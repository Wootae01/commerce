package com.commerce.order.infra;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.commerce.order.domain.OrderCartProductRepository;
import com.commerce.order.domain.row.OrderCartProductRow;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class JdbcOrderCartProductRepository implements OrderCartProductRepository {

	private final JdbcTemplate jdbcTemplate;

	@Override
	public void batchInsert(List<OrderCartProductRow> rows) {
		String sql = """
            insert into order_cart_product (order_id, cart_product_id)
            values (?, ?)
        """;

		jdbcTemplate.batchUpdate(sql, rows, 1000, (ps, row) -> {
			ps.setLong(1, row.orderId());
			ps.setLong(2, row.cartProductId());
		});
	}
}
