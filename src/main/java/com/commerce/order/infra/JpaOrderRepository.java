package com.commerce.order.infra;

import com.commerce.order.domain.OrderRepository;
import com.commerce.order.domain.OrderStatus;
import com.commerce.order.domain.Orders;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

// domain OrderRepository의 구현. 메서드 설명은 domain 인터페이스에 있고, 여기서는 쿼리·락만 선언한다
public interface JpaOrderRepository extends JpaRepository<Orders, Long>, OrderRepository {

	@Override
	@Query("select o from Orders o where o.orderNumber = :orderNumber")
	Optional<Orders> findByOrderNumber(@Param("orderNumber") String orderNumber);

	@Override
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from Orders o where o.id = :id")
	Optional<Orders> findByIdWithLock(@Param("id") Long id);

	@Override
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from Orders o where o.orderNumber = :orderNumber")
	Optional<Orders> findByOrderNumberWithLock(@Param("orderNumber") String orderNumber);

	@Override
	@Query("""
		select o from Orders o
		where o.orderStatus = :orderStatus
		and o.updatedAt <= :updatedBefore
		and o.updatedAt > :updatedAfter
		order by o.lastRecoveryAt asc nulls first, o.updatedAt asc
	""")
	List<Orders> findRecoveryTargets(@Param("orderStatus") OrderStatus orderStatus,
		@Param("updatedBefore") LocalDateTime updatedBefore,
		@Param("updatedAfter") LocalDateTime updatedAfter,
		Limit limit);

	@Override
	@Query("""
		select o from Orders o
		where o.orderStatus = :orderStatus
		and o.updatedAt <= :updatedBefore
	""")
	List<Orders> findRecoveryExpired(@Param("orderStatus") OrderStatus orderStatus,
		@Param("updatedBefore") LocalDateTime updatedBefore);

	@Override
	@Transactional
	@Modifying
	@Query("update Orders o set o.lastRecoveryAt = :at where o.id = :id")
	void markRecoveryAttempted(@Param("id") Long id, @Param("at") LocalDateTime at);

	@Query("""
			select o from Orders o
			join fetch o.orderProducts op
			join fetch op.product p
			join fetch op.productOption
			where o.orderNumber = :orderNumber
	""")
	Optional<Orders> findByOrderNumberWithProduct(@Param("orderNumber") String orderNumber);
}
