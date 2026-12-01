package com.commerce.product.application;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.commerce.order.domain.OrderStatus;
import com.commerce.product.application.row.AdminProductListDTO;
import com.commerce.product.application.row.ProductHomeDTO;
import com.commerce.product.application.row.ProductMainImageRow;

/**
 * 상품 화면용 조회. 엔티티가 아니라 화면에 필요한 모양(Row)만 읽는다.
 * 구현은 infra의 Spring Data 인터페이스(JpaProductQueryRepository)다.
 */
public interface ProductQueryRepository {

	// 주문 내역 이미지 조회용. 삭제된 상품도 지난 주문에서 보여야 하므로 거르지 않는다
	List<ProductMainImageRow> findMainImages(List<Long> productIds);

	Page<ProductHomeDTO> findHomeProducts(Pageable pageable);

	List<ProductHomeDTO> findHomeProductsByIds(List<Long> productIds);

	List<ProductHomeDTO> findHomeProductsByFeatured();

	Page<AdminProductListDTO> findAdminProductListDTO(Pageable pageable);

	Page<ProductHomeDTO> searchProducts(String keyword, Integer minPrice, Integer maxPrice, Pageable pageable);

	// 판매량순 검색. 주문·결제를 조인한다(product→order 의존, #43에서 정리)
	Page<ProductHomeDTO> searchProductBySales(String keyword, Integer minPrice, Integer maxPrice, LocalDateTime since,
		List<OrderStatus> statuses, Pageable pageable);
}
