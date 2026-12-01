package com.commerce.product.infra;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.commerce.product.domain.ProductOption;
import com.commerce.product.domain.ProductOptionRepository;

// domain ProductOptionRepository의 구현. updateOptionStock은 fragment(ProductOptionStockUpdateImpl)가 맡는다
public interface JpaProductOptionRepository
	extends JpaRepository<ProductOption, Long>, ProductOptionRepository, ProductOptionStockUpdate {

	// JpaRepository와 domain에 같은 메서드가 있어 Jpa 타입으로 부르면 모호하다. 여기서 하나로 합친다
	@Override
	Optional<ProductOption> findById(Long id);

	@Override
	@Query("select o from ProductOption o where o.product.id = :productId and o.deletedAt is null")
	List<ProductOption> findByProductId(@Param("productId") Long productId);
}
