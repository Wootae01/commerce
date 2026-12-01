package com.commerce.order.infra;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.commerce.order.domain.OrderProduct;
import com.commerce.order.domain.OrderStatus;
import com.commerce.order.application.row.OrderItemRow;
import com.commerce.product.application.row.ProductSoldRow;

public interface OrderProductRepository extends JpaRepository<OrderProduct, Long> {
	@Query("""
		    select new com.commerce.order.application.row.OrderItemRow(
		        o.id,
		        p.id,
		        p.name,
		        po.name,
		        op.quantity,
		        op.price
		    )
		    from OrderProduct op
		    join op.order o
		    join op.product p
		    join op.productOption po
		    where o.id in :orderIds
		    order by o.createdAt desc
		""")
	List<OrderItemRow> findOrderItemsByOrderIds(@Param("orderIds") List<Long> orderIds);

	@Query("select op from OrderProduct op join fetch op.product where op.order.id = :orderId")
	List<OrderProduct> findOrderProductByOrderIdWithProduct(Long orderId);

	@Query("""
	  select new com.commerce.product.application.row.ProductSoldRow(op.product.id, sum(op.quantity))
	  from OrderProduct op
	  join op.order o
	  join Payment pay on pay.order = o
	  where o.orderStatus in :statuses
		and pay.approvedAt >= :since
	  group by op.product.id
	  order by sum(op.quantity) desc
	""")
	List<ProductSoldRow> findPopularProducts( List<OrderStatus> statuses, LocalDateTime since,  Pageable pageable);
}
