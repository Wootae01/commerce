package com.commerce.product.infra;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.commerce.order.domain.OrderStatus;
import com.commerce.product.application.ProductQueryRepository;
import com.commerce.product.application.row.AdminProductListDTO;
import com.commerce.product.application.row.ProductHomeDTO;
import com.commerce.product.application.row.ProductMainImageRow;
import com.commerce.product.domain.Product;

// application ProductQueryRepository의 구현. 저장소(JpaProductRepository)와 빈을 나눈다(#78과 같은 방식)
public interface JpaProductQueryRepository extends Repository<Product, Long>, ProductQueryRepository {

	@Override
	@Query("""
	  select new com.commerce.product.application.row.ProductMainImageRow(p.id, mi.storeFileName)
	  from Product p
	  left join p.mainImage mi
	  where p.id in :productIds
	""")
	List<ProductMainImageRow> findMainImages(@Param("productIds") List<Long> productIds);

	@Override
	@Query(value = """
			select new com.commerce.product.application.row.ProductHomeDTO(p.id, mi.storeFileName, p.name, p.price)
			from Product p
			left join p.mainImage mi
			where p.deletedAt is null
		""",
		countQuery = """
				select count(p) from Product p where p.deletedAt is null
			""")
	Page<ProductHomeDTO> findHomeProducts(Pageable pageable);

	@Override
	@Query("""
			select new com.commerce.product.application.row.ProductHomeDTO(p.id, mi.storeFileName, p.name, p.price)
			from Product p
			left join p.mainImage mi
			where p.id in :productIds
			and p.deletedAt is null
			order by p.createdAt desc
		""")
	List<ProductHomeDTO> findHomeProductsByIds(@Param("productIds") List<Long> productIds);

	@Override
	@Query("""
			select new com.commerce.product.application.row.ProductHomeDTO(p.id, mi.storeFileName, p.name, p.price)
			from Product p
			left join p.mainImage mi
			where p.featured = true
			and p.deletedAt is null
			order by p.featuredRank asc
		""")
	List<ProductHomeDTO> findHomeProductsByFeatured();

	@Override
	@Query(value = """
				select new com.commerce.product.application.row.AdminProductListDTO(p.id, p.name, p.price, coalesce(sum(o.stock), 0), mi.storeFileName, p.createdAt, p.featured, p.featuredRank)
				from Product p
				left join p.mainImage mi
				left join p.options o on o.deletedAt is null
				where p.deletedAt is null
				group by p.id, p.name, p.price, mi.storeFileName, p.createdAt, p.featured, p.featuredRank
		""", countQuery = "select count(p) from Product p where p.deletedAt is null")
	Page<AdminProductListDTO> findAdminProductListDTO(Pageable pageable);

	@Override
	@Query(value = """
		select new com.commerce.product.application.row.ProductHomeDTO(p.id, mi.storeFileName, p.name, p.price, p.createdAt)
		from Product p
		left join p.mainImage mi
		where (:keyword is null or p.name like %:keyword%)
		and (:minPrice is null or p.price >= :minPrice)
		and (:maxPrice is null or p.price <= :maxPrice)
		and p.deletedAt is null
""", countQuery = """
	select count(distinct p) from Product p
		where (:keyword is null or p.name like %:keyword%)
		and (:minPrice is null or p.price >= :minPrice)
		and (:maxPrice is null or p.price <= :maxPrice)
		and p.deletedAt is null
""")
	Page<ProductHomeDTO> searchProducts(@Param("keyword") String keyword, @Param("minPrice") Integer minPrice,
		@Param("maxPrice") Integer maxPrice, Pageable pageable);

	@Override
	@Query(value = """
	select new com.commerce.product.application.row.ProductHomeDTO(p.id, mi.storeFileName, p.name, p.price, p.createdAt)
	from Product p
	left join p.mainImage mi
	left join OrderProduct op on op.product = p
	left join op.order o on o.orderStatus in :statuses
	left join Payment pay on pay.order = o and pay.approvedAt >= :since
	where (:keyword is null or p.name like %:keyword%)
		and (:minPrice is null or p.price >= :minPrice)
		and (:maxPrice is null or p.price <= :maxPrice)
		and p.deletedAt is null
	group by p.id, mi.storeFileName, p.name, p.price, p.createdAt
	order by coalesce(sum(op.quantity), 0) desc
""", countQuery = """
	select count(distinct p) from Product p
			where (:keyword is null or p.name like %:keyword%)
			and (:minPrice is null or p.price >= :minPrice)
			and (:maxPrice is null or p.price <= :maxPrice)
			and p.deletedAt is null
""")
	Page<ProductHomeDTO> searchProductBySales(@Param("keyword") String keyword, @Param("minPrice") Integer minPrice,
		@Param("maxPrice") Integer maxPrice, @Param("since") LocalDateTime since,
		@Param("statuses") List<OrderStatus> statuses, Pageable pageable);
}
