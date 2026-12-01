package com.commerce.order.infra;

import static org.assertj.core.api.Assertions.*;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import com.commerce.order.domain.OrderProduct;
import com.commerce.order.domain.OrderProductRepository;
import com.commerce.order.domain.OrderRepository;
import com.commerce.order.domain.Orders;
import com.commerce.order.domain.row.OrderProductRow;
import com.commerce.payment.application.PaymentIntegrationTestSupport;

/**
 * 저장소 인터페이스는 domain에 두고 구현은 Spring Data(infra)에 맡기는 방식이 실제로 연결되는지 확인한다(#78).
 * - domain 인터페이스로 부른 batchInsert가 infra의 JDBC fragment 구현으로 간다
 * - domain 인터페이스로 부른 메서드에 infra에서 다시 선언한 @Query·@Lock이 적용된다
 */
class OrderRepositoryWiringTest extends PaymentIntegrationTestSupport {

	@Autowired OrderRepository orders;
	@Autowired OrderProductRepository orderProducts;
	@Autowired TransactionTemplate transactionTemplate;

	@Test
	@DisplayName("domain 저장소로 부른 batchInsert가 JDBC fragment로 실제로 저장된다")
	void batchInsert_viaDomainInterface_savedByFragment() {
		// given - 주문 상품 1줄짜리 주문
		Orders order = prepareOrder();

		// when
		orderProducts.batchInsert(List.of(new OrderProductRow(order.getId(), productId, optionId, 1000, 2)));

		// then - infra에서 다시 선언한 join fetch 조회도 domain 타입으로 부른다
		List<OrderProduct> saved = orderProducts.findOrderProductByOrderIdWithProduct(order.getId());
		assertThat(saved).hasSize(2);
		assertThat(saved).extracting(OrderProduct::getQuantity).containsExactlyInAnyOrder(1, 2);
	}

	@Test
	@DisplayName("domain 저장소로 부른 findByIdWithLock에 infra에서 선언한 비관적 락이 걸린다")
	void findByIdWithLock_viaDomainInterface_locksRow() throws Exception {
		// given - 다른 트랜잭션이 같은 주문을 락으로 읽고 0.5초 붙잡는다
		Long orderId = prepareOrder().getId();
		CountDownLatch locked = new CountDownLatch(1);
		ExecutorService executor = Executors.newSingleThreadExecutor();
		Future<?> holder = executor.submit(() -> transactionTemplate.executeWithoutResult(status -> {
			orders.findByIdWithLock(orderId);
			locked.countDown();
			sleep(500);
		}));
		locked.await();

		// when - 같은 주문을 락으로 읽으면 앞 트랜잭션이 끝날 때까지 기다린다
		long start = System.nanoTime();
		transactionTemplate.executeWithoutResult(status -> orders.findByIdWithLock(orderId));
		long waitedMs = (System.nanoTime() - start) / 1_000_000;
		holder.get();
		executor.shutdown();

		// then
		assertThat(waitedMs).isGreaterThanOrEqualTo(300);
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
