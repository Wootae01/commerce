package com.commerce.payment.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.commerce.cart.domain.CartProduct;
import com.commerce.cart.infra.JpaCartProductRepository;
import com.commerce.cart.infra.JpaCartRepository;
import com.commerce.cart.application.CartService;
import com.commerce.order.domain.OrderStatus;
import com.commerce.order.domain.OrderType;
import com.commerce.global.domain.RoleType;
import com.commerce.global.domain.ApiException;
import com.commerce.user.application.CurrentUserService;
import com.commerce.config.IntegrationTest;
import com.commerce.order.domain.Orders;
import com.commerce.order.application.dto.OrderCreateRequestDTO;
import com.commerce.order.infra.JpaOrderProductRepository;
import com.commerce.order.infra.JpaOrderRepository;
import com.commerce.order.application.OrderCommandService;
import com.commerce.payment.domain.Payment;
import com.commerce.payment.application.PgPayment;
import com.commerce.payment.domain.PaymentType;
import com.commerce.payment.infra.JpaPaymentRepository;
import com.commerce.product.domain.Product;
import com.commerce.product.domain.ProductOption;
import com.commerce.product.infra.JpaProductOptionRepository;
import com.commerce.product.infra.JpaProductRepository;
import com.commerce.user.domain.User;
import com.commerce.user.infra.JpaUserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 결제 결과 반영(성공 처리·실패 처리) 테스트
 * 요청 처리 중 확정과 보정 스케줄러가 같은 주문에 여러 번·동시에 반영해도 상태는 한 번만 바뀌어야 한다.
 */
@IntegrationTest
class PaymentResultApplyTest {

	private static final int INITIAL_STOCK = 10;
	private static final FailureReason REJECTED = new FailureReason("REJECT_CARD_COMPANY", "카드사에서 승인을 거절했습니다.");

	@Autowired PaymentTxService paymentTxService;
	@Autowired OrderCommandService orderCommandService;
	@Autowired JpaOrderRepository orderRepository;
	@Autowired JpaOrderProductRepository orderProductRepository;
	@Autowired JpaProductRepository productRepository;
	@Autowired JpaProductOptionRepository productOptionRepository;
	@Autowired JpaUserRepository userRepository;
	@Autowired JpaCartRepository cartRepository;
	@Autowired JpaCartProductRepository cartProductRepository;
	@Autowired CartService cartService;
	@Autowired ObjectMapper objectMapper;
	@Autowired JdbcTemplate jdbcTemplate;
	@Autowired JpaPaymentRepository paymentRepository;

	@MockitoBean CurrentUserService currentUserService;

	private User user;
	private Long productId;
	private Long optionId;

	@BeforeEach
	void setUp() {
		user = userRepository.save(User.builder()
			.customerPaymentKey("customerPaymentKey")
			.email("c@naver.com")
			.name("홍길동")
			.phone("01012345678")
			.role(RoleType.ROLE_USER)
			.username("username")
			.build());
		when(currentUserService.getCurrentUser()).thenReturn(user);

		Product product = new Product();
		product.update(1000, "상품1", "설명");
		ProductOption option = new ProductOption("단품", INITIAL_STOCK, 0);
		product.addOption(option);
		productId = productRepository.save(product).getId();
		optionId = option.getId();
	}

	@AfterEach
	void cleanUp() {
		jdbcTemplate.update("delete from order_cart_product");
		orderProductRepository.deleteAllInBatch();
		paymentRepository.deleteAllInBatch();
		orderRepository.deleteAllInBatch();
		cartProductRepository.deleteAllInBatch();
		cartRepository.deleteAllInBatch();
		productOptionRepository.deleteAllInBatch();
		productRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	@DisplayName("결제 실패한 주문에 결제 성공이 반영되면, 예외 없이 결제 실패를 유지한다")
	void applySuccess_canceledOrder_ignored() throws Exception {
		// given - 결제 진행 중 → 토스 실패로 결제 실패(재고 복원)
		Orders order = pendingOrder();
		paymentTxService.applyPaymentFailure(order.getOrderNumber(), REJECTED);

		// when
		paymentTxService.applyPaymentSuccess(order.getOrderNumber(), tossDone());

		// then
		Orders after = orderRepository.findByOrderNumber(order.getOrderNumber()).orElseThrow();
		assertThat(after.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
		assertThat(paymentRepository.findByOrderId(after.getId()).orElseThrow().getApprovedAt())
			.as("결제 성공 정보가 기록되지 않음").isNull();
		assertThat(stock()).isEqualTo(INITIAL_STOCK);
	}

	@Test
	@DisplayName("이미 결제 완료된 주문에 결제 실패가 반영되면, 재고를 복원하지 않고 결제 완료 상태를 유지한다")
	void restoreStock_paidOrder_ignored() throws Exception {
		// given - 결제 진행 중 → 결제 성공(재고 차감 유지)
		Orders order = pendingOrder();
		paymentTxService.applyPaymentSuccess(order.getOrderNumber(), tossDone());

		// when
		paymentTxService.applyPaymentFailure(order.getOrderNumber(), REJECTED);

		// then
		Orders after = orderRepository.findByOrderNumber(order.getOrderNumber()).orElseThrow();
		assertThat(after.getOrderStatus()).isEqualTo(OrderStatus.PAID);
		assertThat(stock()).isEqualTo(INITIAL_STOCK - 1);
	}

	@Test
	@DisplayName("이미 결제 실패한 주문에 다른 실패가 또 반영되면, 먼저 남긴 실패 이유를 그대로 둔다")
	void applyFailure_failedOrder_firstReasonKept() throws Exception {
		// given - 결제 진행 중 → 토스 거절로 결제 실패
		Orders order = pendingOrder();
		paymentTxService.applyPaymentFailure(order.getOrderNumber(), REJECTED);

		// when - 다른 쪽(보정 스케줄러 등)이 결제 조회로 확정한 실패를 늦게 반영
		paymentTxService.applyPaymentFailure(order.getOrderNumber(),
			new FailureReason("EXPIRED", "결제 시간이 만료되었습니다."));

		// then
		Payment payment = paymentRepository.findByOrderId(order.getId()).orElseThrow();
		assertThat(payment.getFailureCode()).isEqualTo("REJECT_CARD_COMPANY");
		assertThat(payment.getFailureMessage()).isEqualTo("카드사에서 승인을 거절했습니다.");
		assertThat(stock()).as("재고는 한 번만 복원").isEqualTo(INITIAL_STOCK);
	}

	@Test
	@DisplayName("실패 이유 문장이 255자보다 길면 255자까지만 남기고 결제 실패는 그대로 반영한다")
	void applyFailure_longMessage_truncatedTo255() throws Exception {
		// given
		Orders order = pendingOrder();
		String longMessage = "가".repeat(300);

		// when
		paymentTxService.applyPaymentFailure(order.getOrderNumber(), new FailureReason("SOME_CODE", longMessage));

		// then
		Payment payment = paymentRepository.findByOrderId(order.getId()).orElseThrow();
		assertThat(payment.getFailureMessage()).isEqualTo("가".repeat(255));
		Orders after = orderRepository.findByOrderNumber(order.getOrderNumber()).orElseThrow();
		assertThat(after.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
	}

	@Test
	@DisplayName("결제를 시작할 수 없는 주문(이미 취소됨)이면 결제 시작이 거절되고, 결제 정보가 생기지 않으며 재고도 그대로다")
	void startPayment_rejected_noPaymentCreated() {
		// given - 결제를 시도하지 않고 취소된 주문
		Orders order = orderCommandService.prepareOrder(user, orderForm(OrderType.BUY_NOW));
		jdbcTemplate.update("update orders set order_status = 'CANCELED' where order_id = ?", order.getId());

		// when & then
		assertThatThrownBy(() -> paymentTxService.lockAndDeductStock(order.getOrderNumber(), "paymentKey"))
			.isInstanceOf(ApiException.class);

		assertThat(paymentRepository.findByOrderId(order.getId())).as("결제 정보").isEmpty();
		assertThat(stock()).as("재고").isEqualTo(INITIAL_STOCK);
	}

	@Test
	@DisplayName("로그인 정보가 없어도(보정 스케줄러) 장바구니 주문의 결제 성공을 반영하면, 주문자의 장바구니 상품을 삭제한다")
	void applySuccess_withoutLogin_deletesOrdererCart() throws Exception {
		// given - 장바구니에 담고 장바구니 주문 → 결제 진행 중
		cartService.addCart(user, productId, optionId, 1);
		Long cartProductId = cartProductRepository.findAll().get(0).getId();

		OrderCreateRequestDTO dto = orderForm(OrderType.CART);
		dto.setCartProductIds(List.of(cartProductId));
		Orders order = orderCommandService.prepareOrder(user, dto);
		paymentTxService.lockAndDeductStock(order.getOrderNumber(), "paymentKey");

		SecurityContextHolder.clearContext();

		// when
		paymentTxService.applyPaymentSuccess(order.getOrderNumber(), tossDone());

		// then
		Orders after = orderRepository.findByOrderNumber(order.getOrderNumber()).orElseThrow();
		assertThat(after.getOrderStatus()).isEqualTo(OrderStatus.PAID);

		CartProduct cartProduct = cartProductRepository.findById(cartProductId).orElseThrow();
		assertThat(cartProduct.isDeleted()).isTrue();
		assertThat(cartProduct.getDeletedBy()).isEqualTo("username");
	}

	@Test
	@DisplayName("결제 성공 반영 중에 결제 실패가 겹쳐 들어오면, 먼저 시작한 성공만 반영되고 재고는 복원되지 않는다")
	void applySuccessAndRestoreStock_concurrent_onlyFirstApplied() throws Exception {
		// given
		Orders order = pendingOrder();

		// 성공 반영이 주문 상태를 확인한 뒤(토스 응답의 결제 수단을 읽는 시점) 멈추게 한다
		CountDownLatch successPaused = new CountDownLatch(1);
		CountDownLatch resumeSuccess = new CountDownLatch(1);
		PgPayment tossResponse = spy(tossDone());
		doAnswer(invocation -> {
			successPaused.countDown();
			resumeSuccess.await(5, TimeUnit.SECONDS);
			return invocation.callRealMethod();
		}).when(tossResponse).paymentType();

		// when
		ExecutorService pool = Executors.newFixedThreadPool(2);
		Future<?> success = pool.submit(() ->
			paymentTxService.applyPaymentSuccess(order.getOrderNumber(), tossResponse));
		assertThat(successPaused.await(5, TimeUnit.SECONDS)).isTrue();

		Future<?> failure = pool.submit(() -> paymentTxService.applyPaymentFailure(order.getOrderNumber(), REJECTED));
		// - 락이 없으면: 실패 반영이 결제 진행 중 상태를 보고 바로 재고 복원·결제 실패까지 끝낸다
		// - 락이 있으면: 성공 반영이 끝날 때까지 주문 행 락에서 기다린다
		Thread.sleep(1000);
		resumeSuccess.countDown();

		success.get(10, TimeUnit.SECONDS);
		failure.get(10, TimeUnit.SECONDS);
		pool.shutdown();

		// then
		Orders after = orderRepository.findByOrderNumber(order.getOrderNumber()).orElseThrow();
		assertThat(after.getOrderStatus()).as("주문 상태").isEqualTo(OrderStatus.PAID);
		assertThat(stock()).as("재고").isEqualTo(INITIAL_STOCK - 1);
	}

	// 바로구매 주문 생성 → 결제 확정 시작(PAYMENT_PENDING, 재고 차감)
	@Test
	@DisplayName("결제 성공을 반영하면 주문의 결제 완료 시각과 결제 승인 시각이 같은 값으로 적힌다")
	void applySuccess_paidAtEqualsApprovedAt() throws Exception {
		// given
		Orders order = pendingOrder();

		// when
		paymentTxService.applyPaymentSuccess(order.getOrderNumber(), tossDone());

		// then
		Orders after = orderRepository.findByOrderNumber(order.getOrderNumber()).orElseThrow();
		Payment payment = paymentRepository.findByOrderId(after.getId()).orElseThrow();
		assertThat(after.getPaidAt()).isEqualTo(tossDone().approvedAt());
		assertThat(payment.getApprovedAt()).isEqualTo(after.getPaidAt());
	}

	private Orders pendingOrder() {
		Orders order = orderCommandService.prepareOrder(user, orderForm(OrderType.BUY_NOW));
		paymentTxService.lockAndDeductStock(order.getOrderNumber(), "paymentKey");
		return order;
	}

	private OrderCreateRequestDTO orderForm(OrderType orderType) {
		OrderCreateRequestDTO dto = new OrderCreateRequestDTO();
		dto.setName("홍길동");
		dto.setPhone("01012345678");
		dto.setAddress("서울");
		dto.setAddressDetail("어딘가");
		dto.setOrderType(orderType);
		dto.setProductId(productId);
		dto.setOptionId(optionId);
		dto.setQuantity(1);
		return dto;
	}

	private PgPayment tossDone() {
		return new PgPayment(PgStatus.APPROVED, "DONE", PaymentType.CARD, LocalDateTime.of(2026, 1, 3, 1, 23, 45), null, null, null);
	}

	private int stock() {
		return productOptionRepository.findById(optionId).orElseThrow().getStock();
	}
}
