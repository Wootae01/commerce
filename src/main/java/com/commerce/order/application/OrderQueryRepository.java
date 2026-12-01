package com.commerce.order.application;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.commerce.order.application.row.AdminOrderRow;
import com.commerce.order.application.row.OrderHeaderRow;
import com.commerce.order.application.row.OrderItemRow;
import com.commerce.order.domain.OrderStatus;
import com.commerce.user.domain.User;

/**
 * 주문 화면용 조회. 엔티티가 아니라 화면에 필요한 모양(Row)만 읽는다.
 * 구현은 infra의 Spring Data 인터페이스(JpaOrderQueryRepository)다.
 */
public interface OrderQueryRepository {

	// 사용자 주문 목록. 결제창을 닫아 남은 결제 준비(READY) 주문은 사용자에게 주문이 아니므로 뺀다
	Page<OrderHeaderRow> findOrderHeaders(User user, Pageable pageable);

	// 주문 목록에 보일 주문 상품 줄
	List<OrderItemRow> findOrderItemsByOrderIds(List<Long> orderIds);

	// 관리자 주문 목록. 결제 수단은 여기서 읽지 않고 PaymentInfoReader로 따로 받는다
	Page<AdminOrderRow> searchAdminOrders(String keyword, LocalDateTime startDateTime, LocalDateTime endDateTime,
		OrderStatus orderStatus, Pageable pageable);
}
