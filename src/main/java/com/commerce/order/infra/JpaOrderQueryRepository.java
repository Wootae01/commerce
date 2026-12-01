package com.commerce.order.infra;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.commerce.order.application.OrderQueryRepository;
import com.commerce.order.application.row.AdminOrderRow;
import com.commerce.order.application.row.OrderHeaderRow;
import com.commerce.order.application.row.OrderItemRow;
import com.commerce.order.domain.OrderStatus;
import com.commerce.order.domain.Orders;
import com.commerce.product.application.row.ProductSoldRow;
import com.commerce.user.domain.User;

/**
 * application OrderQueryRepository의 구현. 저장소(JpaOrderRepository)와 빈을 나눠, 조회만 따로 가짜로 바꿀 수 있고
 * Repository만 상속해 save·delete 같은 메서드가 없다.
 */
public interface JpaOrderQueryRepository extends Repository<Orders, Long>, OrderQueryRepository {

	@Override
	@Query(value = """
    select new com.commerce.order.application.row.OrderHeaderRow(
        o.id, o.orderNumber, o.createdAt, o.orderStatus, o.amount.finalPrice
    )
    from Orders o
    where o.user = :user
      and o.orderStatus <> com.commerce.order.domain.OrderStatus.READY
    order by o.createdAt desc
""", countQuery = """
    select count(o) from Orders o
    where o.user = :user
      and o.orderStatus <> com.commerce.order.domain.OrderStatus.READY
""")
	Page<OrderHeaderRow> findOrderHeaders(@Param("user") User user, Pageable pageable);

	@Override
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

	@Override
	@Query(value = """
		select new com.commerce.order.application.row.AdminOrderRow(
			o.id, o.orderNumber, o.createdAt, u.name, o.receiverPhone, o.amount.finalPrice, o.orderStatus
		)
		from Orders o
		join o.user u
		where (:orderStatus is null or o.orderStatus = :orderStatus)
		and (:keyword is null
			or o.orderNumber like concat('%', :keyword, '%')
			or u.name like concat('%', :keyword, '%')
			or o.receiverPhone like concat('%', :keyword, '%')
			)
		and (:startDateTime is null or o.createdAt >= :startDateTime)
		and (:endDateTime is null or o.createdAt <= :endDateTime)
		order by o.createdAt desc
	""")
	Page<AdminOrderRow> searchAdminOrders(@Param("keyword") String keyword,
		@Param("startDateTime") LocalDateTime startDateTime,
		@Param("endDateTime") LocalDateTime endDateTime,
		@Param("orderStatus") OrderStatus orderStatus,
		Pageable pageable
	);

	@Override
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
	List<ProductSoldRow> findPopularProducts(@Param("statuses") List<OrderStatus> statuses,
		@Param("since") LocalDateTime since, Pageable pageable);
}
