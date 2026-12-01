package com.commerce.order.infra;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.commerce.order.domain.OrderProduct;
import com.commerce.order.domain.OrderStatus;
import com.commerce.product.application.ProductSalesReader;
import com.commerce.product.application.row.ProductHomeDTO;
import com.commerce.product.application.row.ProductSoldRow;

/**
 * product ProductSalesReader의 구현. 판매는 "판매로 치는 상태({@link OrderStatus#SOLD})이고 결제 완료 시각(paidAt)이
 * 기간 안인 주문"이다. 주문 상태와 시각만 보므로 결제(Payment)를 조인하지 않는다.
 */
public interface JpaProductSalesReader extends Repository<OrderProduct, Long>, ProductSalesReader {

	@Override
	default List<ProductSoldRow> findTopSold(LocalDateTime since, int limit) {
		return findTopSold(OrderStatus.SOLD, since, PageRequest.of(0, limit));
	}

	@Override
	default Page<ProductHomeDTO> searchBySales(String keyword, Integer minPrice, Integer maxPrice, LocalDateTime since,
		Pageable pageable) {
		return searchBySales(keyword, minPrice, maxPrice, OrderStatus.SOLD, since, pageable);
	}

	@Query("""
		select new com.commerce.product.application.row.ProductSoldRow(op.product.id, sum(op.quantity))
		from OrderProduct op
		join op.order o
		where o.orderStatus in :statuses
		and o.paidAt >= :since
		group by op.product.id
		order by sum(op.quantity) desc
		""")
	List<ProductSoldRow> findTopSold(@Param("statuses") Collection<OrderStatus> statuses,
		@Param("since") LocalDateTime since, Pageable pageable);

	// 판매가 없는 상품도 목록에 남기려고 주문 상품은 left join하고, 판매로 치는 주문의 수량만 더한다
	@Query(value = """
		select new com.commerce.product.application.row.ProductHomeDTO(p.id, mi.storeFileName, p.name, p.price, p.createdAt)
		from Product p
		left join p.mainImage mi
		left join OrderProduct op on op.product = p
		left join op.order o
		where (:keyword is null or p.name like %:keyword%)
		and (:minPrice is null or p.price >= :minPrice)
		and (:maxPrice is null or p.price <= :maxPrice)
		and p.deletedAt is null
		group by p.id, mi.storeFileName, p.name, p.price, p.createdAt
		order by sum(case when o.orderStatus in :statuses and o.paidAt >= :since then op.quantity else 0 end) desc
		""", countQuery = """
		select count(distinct p) from Product p
		where (:keyword is null or p.name like %:keyword%)
		and (:minPrice is null or p.price >= :minPrice)
		and (:maxPrice is null or p.price <= :maxPrice)
		and p.deletedAt is null
		""")
	Page<ProductHomeDTO> searchBySales(@Param("keyword") String keyword, @Param("minPrice") Integer minPrice,
		@Param("maxPrice") Integer maxPrice, @Param("statuses") Collection<OrderStatus> statuses,
		@Param("since") LocalDateTime since, Pageable pageable);
}
