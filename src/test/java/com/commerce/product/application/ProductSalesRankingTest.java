package com.commerce.product.application;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import com.commerce.config.IntegrationTest;
import com.commerce.global.domain.RoleType;
import com.commerce.order.domain.OrderAmount;
import com.commerce.order.domain.OrderProduct;
import com.commerce.order.domain.OrderStatus;
import com.commerce.order.domain.Orders;
import com.commerce.order.infra.JpaOrderProductRepository;
import com.commerce.order.infra.JpaOrderRepository;
import com.commerce.payment.domain.Payment;
import com.commerce.payment.domain.PaymentType;
import com.commerce.payment.infra.JpaPaymentRepository;
import com.commerce.product.application.row.ProductHomeDTO;
import com.commerce.product.domain.Product;
import com.commerce.product.domain.ProductOption;
import com.commerce.product.domain.ProductSortType;
import com.commerce.product.domain.SalesPeriod;
import com.commerce.product.infra.JpaProductOptionRepository;
import com.commerce.product.infra.JpaProductRepository;
import com.commerce.product.application.dto.ProductSearchRequest;
import com.commerce.user.domain.User;
import com.commerce.user.infra.JpaUserRepository;

/**
 * 판매량은 "지금 판매로 치는 상태(PAID·PREPARING·SHIPPING·DELIVERED)이고, 결제 완료 시각이 기간 안인 주문"의 수량만 센다.
 * 판매량순 검색과 인기 상품이 같은 기준으로 세는지 결과로 확인한다(#43).
 */
@IntegrationTest
class ProductSalesRankingTest {

	private static final String KEYWORD = "판매량기준테스트";

	@Autowired ProductQueryService productQueryService;
	@Autowired JpaUserRepository userRepository;
	@Autowired JpaProductRepository productRepository;
	@Autowired JpaProductOptionRepository productOptionRepository;
	@Autowired JpaOrderRepository orderRepository;
	@Autowired JpaOrderProductRepository orderProductRepository;
	@Autowired JpaPaymentRepository paymentRepository;
	@Autowired RedisTemplate<String, String> redisTemplate;
	@Autowired JdbcTemplate jdbcTemplate;

	private User user;
	private int orderSeq;

	private Product productA;   // 판매 1: 어제 결제 1 + 취소 5 + 결제 안 함 3 + 1년 전 결제 2
	private Product productB;   // 판매 2: 어제 결제 2
	private Product productC;   // 판매 0: 주문 없음
	private Product productD;   // 판매 0: 취소된 주문만

	@BeforeEach
	void setUp() {
		clearPopularCache();
		user = userRepository.save(User.builder()
			.customerPaymentKey("customerPaymentKey")
			.email("c@naver.com")
			.name("홍길동")
			.phone("01012345678")
			.role(RoleType.ROLE_USER)
			.username("username")
			.build());

		LocalDateTime yesterday = LocalDateTime.now().minusDays(1);

		productA = saveProduct("A");
		orderOf(productA, 1, OrderStatus.PAID, yesterday);
		orderOf(productA, 5, OrderStatus.CANCELED, yesterday);
		orderOf(productA, 3, OrderStatus.READY, null);
		orderOf(productA, 2, OrderStatus.DELIVERED, LocalDateTime.now().minusYears(1));

		productB = saveProduct("B");
		orderOf(productB, 2, OrderStatus.SHIPPING, yesterday);

		productC = saveProduct("C");

		productD = saveProduct("D");
		orderOf(productD, 10, OrderStatus.CANCELED, yesterday);
	}

	@AfterEach
	void cleanUp() {
		clearPopularCache();
		orderProductRepository.deleteAllInBatch();
		paymentRepository.deleteAllInBatch();
		orderRepository.deleteAllInBatch();
		productOptionRepository.deleteAllInBatch();
		productRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	@DisplayName("판매량순 검색은 취소·결제 안 함·기간 밖 주문을 세지 않고, 판매가 없는 상품도 0으로 목록에 남는다")
	void searchBySales_countsOnlyPaidInPeriod() {
		ProductSearchRequest request = new ProductSearchRequest();
		request.setKeyword(KEYWORD);
		request.setSortType(ProductSortType.BEST_SELLING);
		request.setSalesPeriod(SalesPeriod.WEEK);

		List<Long> ids = productQueryService.searchProducts(request, PageRequest.of(0, 10))
			.map(ProductHomeDTO::getId).getContent();

		// B(2) > A(1) > C·D(0). 판매 0인 C·D끼리 순서는 정하지 않는다
		assertThat(ids).hasSize(4);
		assertThat(ids.subList(0, 2)).containsExactly(productB.getId(), productA.getId());
		assertThat(ids.subList(2, 4)).containsExactlyInAnyOrder(productC.getId(), productD.getId());
	}

	@Test
	@DisplayName("인기 상품도 같은 기준으로 세고, 판매가 없는 상품은 나오지 않는다")
	void popular_countsOnlyPaidInPeriod() {
		List<Long> ids = productQueryService.findPopularProductHome(7, 100).stream()
			.map(ProductHomeDTO::getId)
			.filter(Set.of(productA.getId(), productB.getId(), productC.getId(), productD.getId())::contains)
			.toList();

		assertThat(ids).containsExactly(productB.getId(), productA.getId());
	}

	private Product saveProduct(String suffix) {
		Product product = new Product();
		product.update(1000, KEYWORD + "-" + suffix, "설명");
		product.addOption(new ProductOption("단품", 100, 0));
		return productRepository.save(product);
	}

	// paidAt이 null이면 결제한 적이 없는 주문(결제 안 함). 결제했으면 결제 승인 기록과 주문의 결제 완료 시각을 같이 남긴다
	private void orderOf(Product product, int quantity, OrderStatus status, LocalDateTime paidAt) {
		Orders order = orderRepository.save(Orders.builder()
			.user(user)
			.orderNumber("SALES-" + (++orderSeq))
			.orderName(product.getName())
			.amount(OrderAmount.forNewOrder(1000 * quantity))
			.orderStatus(status)
			.build());

		orderProductRepository.save(OrderProduct.builder()
			.order(order)
			.product(product)
			.productOption(product.getOptions().get(0))
			.quantity(quantity)
			.price(1000)
			.build());

		if (paidAt != null) {
			Payment payment = Payment.start(order, "pk-" + orderSeq);
			payment.approve(PaymentType.CARD, paidAt);
			paymentRepository.save(payment);
			// 결제 완료 후 취소·배송된 주문도 만들어야 해서 markPaid 대신 직접 적는다
			jdbcTemplate.update("update orders set paid_at = ? where order_id = ?", paidAt, order.getId());
		}
	}

	private void clearPopularCache() {
		Set<String> keys = redisTemplate.keys(ProductCachePolicy.PREFIX_POPULAR_KEY + "*");
		if (keys != null && !keys.isEmpty()) {
			redisTemplate.delete(keys);
		}
	}
}
