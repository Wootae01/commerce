package com.commerce.order.infra;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.commerce.order.domain.OrderProduct;
import com.commerce.order.domain.OrderProductRepository;

// domain OrderProductRepository의 구현. batchInsert는 fragment(OrderProductBatchInsertImpl)가 맡는다
public interface JpaOrderProductRepository
	extends JpaRepository<OrderProduct, Long>, OrderProductRepository, OrderProductBatchInsert {

	@Override
	@Query("select op from OrderProduct op join fetch op.product where op.order.id = :orderId")
	List<OrderProduct> findOrderProductByOrderIdWithProduct(@Param("orderId") Long orderId);
}
