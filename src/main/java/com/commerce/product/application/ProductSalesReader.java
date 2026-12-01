package com.commerce.product.application;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.commerce.product.application.row.ProductHomeDTO;
import com.commerce.product.application.row.ProductSoldRow;

/**
 * 상품별 판매량. 판매량은 주문에서 나오는 숫자이고 어떤 주문을 판매로 칠지는 order가 정하므로, order가 구현한다.
 * product는 order를 모른다(#43).
 */
public interface ProductSalesReader {

	// since 이후 판매 수량이 많은 상품 limit개. 판매가 없는 상품은 나오지 않는다
	List<ProductSoldRow> findTopSold(LocalDateTime since, int limit);

	// 상품 검색을 since 이후 판매 수량이 많은 순으로. 판매가 없는 상품도 판매량 0으로 나온다
	Page<ProductHomeDTO> searchBySales(String keyword, Integer minPrice, Integer maxPrice, LocalDateTime since,
		Pageable pageable);
}
