package com.commerce.order.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;

/**
 * 주문 저장소. 주문(aggregate)을 저장하고 꺼낸다. 화면용 조회는 {@code OrderQueryRepository}(application)에 둔다.
 * 구현은 infra의 Spring Data 인터페이스(JpaOrderRepository)다.
 */
public interface OrderRepository {

	// 주문 상품을 JDBC batch로 넣기 전에 주문 id가 필요해서 바로 flush한다
	Orders saveAndFlush(Orders order);

	List<Orders> findAllById(Iterable<Long> ids);

	Optional<Orders> findByOrderNumber(String orderNumber);

	// 결제 처리 시 동일 주문에 대한 중복 요청을 막기 위해 비관적 락(FOR UPDATE)으로 조회한다
	Optional<Orders> findByIdWithLock(Long id);

	// findByIdWithLock과 같고 주문번호로 조회한다
	Optional<Orders> findByOrderNumberWithLock(String orderNumber);

	/**
	 * 보정 스케줄러 대상: updatedAfter 이후 updatedBefore 이전에 마지막으로 바뀐 상태의 주문.
	 * 아직 처리하지 않은 주문, 처리한 지 오래된 주문 순으로 꺼내서, 결과를 계속 모르는 주문이 앞자리를 차지하지 않게 한다.
	 */
	List<Orders> findRecoveryTargets(OrderStatus orderStatus, LocalDateTime updatedBefore, LocalDateTime updatedAfter,
		Limit limit);

	// 보정 스케줄러가 자동 처리를 그만둔 주문: updatedBefore 이전에 마지막으로 바뀐 상태의 주문
	List<Orders> findRecoveryExpired(OrderStatus orderStatus, LocalDateTime updatedBefore);

	// 보정 스케줄러가 처리한 시각을 남긴다. 벌크 update라 updated_at(PENDING이 된 시각)은 바뀌지 않는다
	void markRecoveryAttempted(Long id, LocalDateTime at);
}
