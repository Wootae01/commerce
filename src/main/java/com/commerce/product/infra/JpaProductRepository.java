package com.commerce.product.infra;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.commerce.product.domain.Product;
import com.commerce.product.domain.ProductRepository;

// domain ProductRepository의 구현. updateFeaturedBatch는 fragment(ProductFeaturedUpdateImpl)가 맡는다
public interface JpaProductRepository extends JpaRepository<Product, Long>, ProductRepository, ProductFeaturedUpdate {

	// JpaRepository와 domain에 같은 메서드가 있어 Jpa 타입으로 부르면 모호하다. 여기서 하나로 합친다
	@Override
	Product save(Product product);

	@Override
	Optional<Product> findById(Long id);

	@Override
	@Query("""
				select p from Product p
				left join fetch p.mainImage
				left join fetch p.images
				where p.id = :productId
				and p.deletedAt is null
			""")
	Optional<Product> findByIdWithImage(@Param("productId") Long productId);

	@Override
	@Query("""
				select p from Product p
				left join fetch p.options
				where p.id = :productId
				and p.deletedAt is null
			""")
	Optional<Product> findByIdWithOptions(@Param("productId") Long productId);
}
