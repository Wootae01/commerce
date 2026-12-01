package com.commerce.payment.application;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.wiremock.spring.EnableWireMock;

import com.commerce.config.IntegrationTest;
import com.commerce.order.domain.Orders;
import com.commerce.payment.infra.JpaPaymentRepository;
import com.commerce.product.domain.Product;
import com.commerce.product.domain.ProductOption;
import com.commerce.user.domain.User;
import com.commerce.order.domain.OrderStatus;
import com.commerce.order.domain.OrderType;
import com.commerce.global.domain.RoleType;
import com.commerce.order.application.dto.OrderCreateRequestDTO;
import com.commerce.payment.application.dto.PayConfirmDTO;
import com.commerce.cart.infra.JpaCartProductRepository;
import com.commerce.cart.infra.JpaCartRepository;
import com.commerce.order.infra.JpaOrderProductRepository;
import com.commerce.order.infra.JpaOrderRepository;
import com.commerce.product.infra.JpaProductRepository;
import com.commerce.product.infra.JpaProductOptionRepository;
import com.commerce.user.infra.JpaUserRepository;
import com.commerce.user.application.CurrentUserService;
import com.commerce.order.application.OrderCommandService;
import com.commerce.cart.application.CartService;

import lombok.extern.slf4j.Slf4j;

@IntegrationTest
@Slf4j
@EnableWireMock
@TestPropertySource(properties = {
	"toss.base-url=${wiremock.server.baseUrl}"
})
class PaymentFacadeTest {

	@Value("${wiremock.server.baseUrl}")
	String wireMockBaseUrl; // 자동으로 넣어줌

	@Autowired
	private PaymentFacade paymentFacade;

	@Autowired
	private OrderCommandService orderCommandService;
	@Autowired
	private JpaOrderRepository orderRepository;
	@Autowired
	private JpaOrderProductRepository orderProductRepository;

	@Autowired JpaProductRepository productRepository;
	@Autowired JpaProductOptionRepository productOptionRepository;
	@Autowired JpaPaymentRepository paymentRepository;

	@MockitoBean CurrentUserService currentUserService;
	@Autowired
	private JpaUserRepository userRepository;
	@Autowired
	private CartService cartService;
	@Autowired
	private JpaCartRepository cartRepository;
	@Autowired
	private JpaCartProductRepository cartProductRepository;

	@BeforeEach
	void stubs() {
		stubFor(post(urlEqualTo("/v1/payments/confirm"))
			.willReturn(aResponse()
				.withStatus(200)
				.withFixedDelay(600)
				.withHeader("Content-Type", "application/json")
				.withBody("""
					{
					  "method": "카드",
					  "approvedAt": "2026-01-03T01:23:45+09:00"
					}
					""")));
	}

	@AfterEach
	void cleanUp() {
		orderProductRepository.deleteAllInBatch(); // orders, product를 물고 있음(자식)
		paymentRepository.deleteAllInBatch();      // orders를 물고 있음(자식)
		orderRepository.deleteAllInBatch();        // user를 물고 있음(자식)
		cartProductRepository.deleteAllInBatch();
		cartRepository.deleteAllInBatch();
		productOptionRepository.deleteAllInBatch();
		productRepository.deleteAllInBatch();      // 더 이상 참조 없을 때
		userRepository.deleteAllInBatch();         // orders가 먼저 삭제되어야 안전
	}

	@Test
	@DisplayName("pay confirm 카트 주문 테스트")
	void payConfirmByCartOrder() {
		// given
		// 사용자 생성
		User user = User.builder()
			.customerPaymentKey("customerPaymentKey")
			.email("c@naver.com")
			.name("홍길동")
			.phone("01012345678")
			.role(RoleType.ROLE_USER)
			.username("username")
			.build();
		user = userRepository.save(user);

		Mockito.when(currentUserService.getCurrentUser()).thenReturn(user);

		int stock = 100;
		int quantity = 1;

		// 상품 생성
		Product product = new Product();
		product.update(1000, "상품1", "설명");
		ProductOption option = new ProductOption("단품", stock, 0);
		product.addOption(option);
		product = productRepository.save(product);

		// 카트 담기
		cartService.addCart(user, product.getId(), option.getId(), quantity);

		// 주문 준비
		OrderCreateRequestDTO dto = new OrderCreateRequestDTO();
		dto.setName("홍길동");
		dto.setPhone("01012345678");
		dto.setAddress("서울");
		dto.setAddressDetail("어딘가");
		dto.setOrderType(OrderType.BUY_NOW);
		dto.setProductId(product.getId());
		dto.setOptionId(option.getId());
		dto.setQuantity(quantity);

		Orders orders = orderCommandService.prepareOrder(user, dto);

		String orderNumber = orders.getOrderNumber();
		String paymentKey = UUID.randomUUID().toString();
		int amount = orders.getFinalPrice();



		PayConfirmDTO payConfirmDTO = new PayConfirmDTO(paymentKey, orderNumber, amount);

		// when
		paymentFacade.confirm(payConfirmDTO,user.getId());

		// then
		ProductOption afterOption = productOptionRepository.findById(option.getId()).orElseThrow();
		Orders afterOrder = orderRepository.findByOrderNumber(orderNumber).orElseThrow();

		assertThat(afterOption.getStock()).isEqualTo(stock - quantity);
		assertThat(afterOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
		assertThat(paymentRepository.findByOrderId(afterOrder.getId()).orElseThrow().getApprovedAt())
			.isEqualTo(LocalDateTime.of(2026, 1, 3, 1, 23, 45));
	}


	@Test
	@DisplayName("payConfirm 메서드 동시성 테스트")
	void concurrencyPayConfirm() throws InterruptedException {

		// given
		// 사용자 생성
		User user = User.builder()
			.customerPaymentKey("customerPaymentKey")
			.email("c@naver.com")
			.name("홍길동")
			.phone("01012345678")
			.role(RoleType.ROLE_USER)
			.username("username")
			.build();
		user = userRepository.save(user);

		Mockito.when(currentUserService.getCurrentUser()).thenReturn(user);


		// 상품 생성
		Product product = new Product();
		product.update(1000, "상품1", "설명");
		ProductOption option = new ProductOption("단품", 100, 0);
		product.addOption(option);
		product = productRepository.save(product);

		// 주문 준비
		OrderCreateRequestDTO dto = new OrderCreateRequestDTO();
		dto.setName("홍길동");
		dto.setPhone("01012345678");
		dto.setAddress("서울");
		dto.setAddressDetail("어딘가");
		dto.setOrderType(OrderType.BUY_NOW);
		dto.setProductId(product.getId());
		dto.setOptionId(option.getId());
		dto.setQuantity(1);

		int n = 50;

		// 서로 다른 주문 준비
		List<PayConfirmDTO> reqs = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			Orders orders = orderCommandService.prepareOrder(user, dto);

			String orderNumber = orders.getOrderNumber();
			String paymentKey = "test_payment_key_concurrency" + i;
			int amount = orders.getFinalPrice();

			reqs.add(new PayConfirmDTO(paymentKey, orderNumber, amount));
		}

		// when
		ExecutorService pool = Executors.newFixedThreadPool(32);
		CountDownLatch done = new CountDownLatch(n);
		AtomicInteger fail = new AtomicInteger();

		for (int i = 0; i < n; i++) {
			final int index = i;
			final Long userId = user.getId();

			pool.submit(() -> {
				try {
					paymentFacade.confirm(reqs.get(index), userId);
				} catch (Exception e) {
					fail.incrementAndGet();
					log.error("pay confirm 실패", e);
				} finally {
					done.countDown();
				}
			});
		}

		boolean finished = done.await(60, TimeUnit.SECONDS);
		pool.awaitTermination(10, TimeUnit.SECONDS);
		pool.shutdown();


		// then
		ProductOption option1 = productOptionRepository.findById(option.getId())
			.orElseThrow();
		List<Orders> all = orderRepository.findAll();
		assertThat(finished).isTrue();
		assertThat(fail.get()).isEqualTo(0);
		assertThat(option1.getStock()).isEqualTo(50);

		for (Orders orders : all) {
			assertThat(orders.getOrderStatus()).isEqualTo(OrderStatus.PAID);
			assertThat(paymentRepository.findByOrderId(orders.getId()).orElseThrow().getApprovedAt())
				.isEqualTo(LocalDateTime.of(2026, 1, 3, 1, 23, 45));
		}

	}

	@Test
	@DisplayName("재고 부족 시 토스 호출 없이 예외 발생")
	void stockExhaustedBeforeToss() {
		// given
		User user = User.builder()
			.customerPaymentKey("customerPaymentKey")
			.email("c@naver.com")
			.name("홍길동")
			.phone("01012345678")
			.role(RoleType.ROLE_USER)
			.username("username")
			.build();
		user = userRepository.save(user);
		Long userId = user.getId();
		Mockito.when(currentUserService.getCurrentUser()).thenReturn(user);

		// 재고 1인 상품 생성
		Product product = new Product();
		product.update(1000, "상품1", "설명");
		ProductOption option = new ProductOption("단품", 1, 0);
		product.addOption(option);
		product = productRepository.save(product);

		OrderCreateRequestDTO dto = new OrderCreateRequestDTO();
		dto.setName("홍길동");
		dto.setPhone("01012345678");
		dto.setAddress("서울");
		dto.setAddressDetail("어딘가");
		dto.setOrderType(OrderType.BUY_NOW);
		dto.setProductId(product.getId());
		dto.setOptionId(option.getId());
		dto.setQuantity(1);

		Orders order1 = orderCommandService.prepareOrder(user, dto);
		Orders order2 = orderCommandService.prepareOrder(user, dto);

		// when - 첫 번째 주문 성공
		PayConfirmDTO req1 = new PayConfirmDTO(
			UUID.randomUUID().toString(), order1.getOrderNumber(), order1.getFinalPrice());
		paymentFacade.confirm(req1, userId);

		// 두 번째 주문 - 재고 부족으로 토스 호출 전 실패
		PayConfirmDTO req2 = new PayConfirmDTO(
			UUID.randomUUID().toString(), order2.getOrderNumber(), order2.getFinalPrice());

		assertThatThrownBy(() -> paymentFacade.confirm(req2, userId))
			.isInstanceOf(Exception.class);

		// then - 토스 confirm은 1번만 호출됨 (두 번째는 재고 차감 단계에서 실패)
		verify(1, postRequestedFor(urlEqualTo("/v1/payments/confirm")));
	}

	@Test
	@DisplayName("토스가 승인을 거절(4xx)하면 재고 복원 및 주문 결제 실패")
	void stockRestoredWhenTossConfirmFails() {
		// given
		User user = User.builder()
			.customerPaymentKey("customerPaymentKey")
			.email("c@naver.com")
			.name("홍길동")
			.phone("01012345678")
			.role(RoleType.ROLE_USER)
			.username("username")
			.build();
		user = userRepository.save(user);
		Long userId = user.getId();
		Mockito.when(currentUserService.getCurrentUser()).thenReturn(user);

		int initialStock = 10;
		Product product = new Product();
		product.update(1000, "상품1", "설명");
		ProductOption option = new ProductOption("단품", initialStock, 0);
		product.addOption(option);
		product = productRepository.save(product);

		OrderCreateRequestDTO dto = new OrderCreateRequestDTO();
		dto.setName("홍길동");
		dto.setPhone("01012345678");
		dto.setAddress("서울");
		dto.setAddressDetail("어딘가");
		dto.setOrderType(OrderType.BUY_NOW);
		dto.setProductId(product.getId());
		dto.setOptionId(option.getId());
		dto.setQuantity(1);

		Orders order = orderCommandService.prepareOrder(user, dto);

		// 토스 confirm 거절(4xx) stub
		stubFor(post(urlEqualTo("/v1/payments/confirm"))
			.willReturn(aResponse()
				.withStatus(400)
				.withHeader("Content-Type", "application/json")
				.withBody("{\"code\": \"REJECT_CARD_PAYMENT\", \"message\": \"한도초과 혹은 잔액부족으로 결제에 실패했습니다.\"}")));

		// when
		PayConfirmDTO req = new PayConfirmDTO(
			UUID.randomUUID().toString(), order.getOrderNumber(), order.getFinalPrice());

		OrderStatus result = paymentFacade.confirm(req, userId);

		// then - 재고 복원, 주문 결제 실패
		ProductOption afterOption = productOptionRepository.findById(option.getId()).orElseThrow();
		Orders afterOrder = orderRepository.findByOrderNumber(order.getOrderNumber()).orElseThrow();
		assertThat(result).isEqualTo(OrderStatus.PAYMENT_FAILED);
		assertThat(afterOption.getStock()).isEqualTo(initialStock);
		assertThat(afterOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
	}

	@Test
	@DisplayName("옵션 상품 결제 시 주문한 옵션의 재고만 차감")
	void payConfirmDeductsOnlyOrderedOptionStock() {
		// given
		User user = User.builder()
			.customerPaymentKey("customerPaymentKey")
			.email("c@naver.com")
			.name("홍길동")
			.phone("01012345678")
			.role(RoleType.ROLE_USER)
			.username("username")
			.build();
		user = userRepository.save(user);
		Long userId = user.getId();
		Mockito.when(currentUserService.getCurrentUser()).thenReturn(user);

		Product product = new Product();
		product.update(1000, "티셔츠", "설명");
		ProductOption m = new ProductOption("M", 10, 0);
		ProductOption l = new ProductOption("L", 10, 1000);
		product.addOption(m);
		product.addOption(l);
		product = productRepository.save(product);

		OrderCreateRequestDTO dto = new OrderCreateRequestDTO();
		dto.setName("홍길동");
		dto.setPhone("01012345678");
		dto.setAddress("서울");
		dto.setAddressDetail("어딘가");
		dto.setOrderType(OrderType.BUY_NOW);
		dto.setProductId(product.getId());
		dto.setOptionId(l.getId());
		dto.setQuantity(2);

		Orders order = orderCommandService.prepareOrder(user, dto);

		// when
		paymentFacade.confirm(new PayConfirmDTO(
			UUID.randomUUID().toString(), order.getOrderNumber(), order.getFinalPrice()), userId);

		// then - L만 2개 줄고 M은 그대로
		assertThat(productOptionRepository.findById(l.getId()).orElseThrow().getStock()).isEqualTo(8);
		assertThat(productOptionRepository.findById(m.getId()).orElseThrow().getStock()).isEqualTo(10);
	}

}