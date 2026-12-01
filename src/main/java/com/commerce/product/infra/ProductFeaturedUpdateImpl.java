package com.commerce.product.infra;

import java.sql.Types;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;

import com.commerce.product.domain.row.FeaturedItem;

import lombok.RequiredArgsConstructor;

// ProductFeaturedUpdate fragment의 JDBC 구현. JpaProductRepository가 이 클래스로 위임한다
@RequiredArgsConstructor
public class ProductFeaturedUpdateImpl implements ProductFeaturedUpdate {

	private final JdbcTemplate jdbcTemplate;

	// 홈 노출 여부 수정
	@Override
	public void updateFeaturedBatch(List<FeaturedItem> items) {

		String sql = """
				update product
				set featured = ?, featured_rank = ?
				where product_id = ?
			""";

		jdbcTemplate.batchUpdate(sql, items, 500, (ps, it) -> {
			ps.setBoolean(1, Boolean.TRUE.equals(it.getFeatured()));

			if (it.getFeaturedRank() == null) {
				ps.setNull(2, Types.INTEGER);
			} else {
				ps.setInt(2, it.getFeaturedRank());
			}
			ps.setLong(3, it.getProductId());

		});
	}
}
