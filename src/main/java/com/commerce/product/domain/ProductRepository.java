package com.commerce.product.domain;

import java.util.List;
import java.util.Optional;

import com.commerce.product.domain.row.FeaturedItem;

/**
 * 상품 저장소. 상품(aggregate)을 저장하고 꺼낸다. 화면용 조회는 {@code ProductQueryRepository}(application)에 둔다.
 * 구현은 infra의 Spring Data 인터페이스(JpaProductRepository)이고, updateFeaturedBatch는 JDBC fragment가 맡는다.
 */
public interface ProductRepository {

	Product save(Product product);

	Optional<Product> findById(Long id);

	// 대표 이미지·상세 이미지를 함께 가져온다. 삭제된 상품은 없다
	Optional<Product> findByIdWithImage(Long productId);

	// 삭제된 옵션도 함께 가져온다. 판매 중인 옵션은 Product.getActiveOptions()로 거른다. 삭제된 상품은 없다
	Optional<Product> findByIdWithOptions(Long productId);

	// 홈 노출 여부·순서를 한 번에 바꾼다(JDBC batch)
	void updateFeaturedBatch(List<FeaturedItem> items);
}
