package com.commerce.payment.application;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.wiremock.spring.EnableWireMock;

import com.commerce.cart.infra.JpaCartProductRepository;
import com.commerce.cart.infra.JpaCartRepository;
import com.commerce.order.domain.OrderStatus;
import com.commerce.order.domain.OrderType;
import com.commerce.global.domain.RoleType;
import com.commerce.user.application.CurrentUserService;
import com.commerce.config.IntegrationTest;
import com.commerce.order.domain.Orders;
import com.commerce.order.application.dto.OrderCreateRequestDTO;
import com.commerce.order.infra.JpaOrderProductRepository;
import com.commerce.order.infra.JpaOrderRepository;
import com.commerce.order.application.OrderCommandService;
import com.commerce.order.application.OrderQueryService;
import com.commerce.payment.application.dto.PayConfirmDTO;
import com.commerce.payment.infra.TossPaymentClient;
import com.commerce.payment.infra.JpaPaymentRepository;
import com.commerce.product.domain.Product;
import com.commerce.product.domain.ProductOption;
import com.commerce.product.infra.JpaProductOptionRepository;
import com.commerce.product.infra.ProductOptionStockUpdateImpl;
import com.commerce.product.infra.JpaProductRepository;
import com.commerce.user.domain.User;
import com.commerce.user.infra.JpaUserRepository;

/**
 * 결제 확정·보정 통합 테스트의 공통 설정과 준비 코드.
 * 설정(어노테이션, Mock 목록)이 같아야 스프링 컨텍스트를 같이 쓰므로, Mock을 더할 때는 여기에 더한다.
 * 토스는 WireMock으로 대신하고, 재고 1개짜리 바로구매 주문을 만든다.
 */
@IntegrationTest
@EnableWireMock
@TestPropertySource(properties = {
	"toss.base-url=${wiremock.server.baseUrl}",
	"toss.payments.secret-key=" + PaymentIntegrationTestSupport.TOSS_SECRET_KEY,
	// 응답 타임아웃 테스트가 10초씩 기다리지 않게 줄인다
	"toss.read-timeout=1s"
})
public abstract class PaymentIntegrationTestSupport {

	protected static final int INITIAL_STOCK = 10;
	protected static final String TOSS_SECRET_KEY = "test_sk_commerce";

	@Autowired protected PaymentFacade paymentFacade;
	@Autowired protected PaymentRecoveryScheduler paymentRecoveryScheduler;
	@Autowired protected OrderQueryService orderQueryService;
	@Autowired protected OrderCommandService orderCommandService;
	@Autowired protected JpaOrderRepository orderRepository;
	@Autowired protected JpaOrderProductRepository orderProductRepository;
	@Autowired protected JpaProductRepository productRepository;
	@Autowired protected JpaProductOptionRepository productOptionRepository;
	@Autowired protected JpaUserRepository userRepository;
	@Autowired protected JpaCartRepository cartRepository;
	@Autowired protected JpaCartProductRepository cartProductRepository;
	@Autowired protected JdbcTemplate jdbcTemplate;
	@Autowired protected JpaPaymentRepository paymentRepository;

	@MockitoBean protected CurrentUserService currentUserService;
	// 재고 차감(updateOptionStock)을 가로채거나 호출 횟수를 본다. Spring Data 프록시가 아니라 진짜 메서드가 있는 fragment 구현을 spy한다
	@MockitoSpyBean protected ProductOptionStockUpdateImpl optionStockUpdate;
	@MockitoSpyBean protected TossPaymentClient tossPaymentClient;

	protected User user;
	protected Long userId;
	protected Long productId;
	protected Long optionId;

	@BeforeEach
	protected void setUpUserAndProduct() {
		user = userRepository.save(User.builder()
			.customerPaymentKey("customerPaymentKey")
			.email("c@naver.com")
			.name("홍길동")
			.phone("01012345678")
			.role(RoleType.ROLE_USER)
			.username("username")
			.build());
		when(currentUserService.getCurrentUser()).thenReturn(user);
		userId = user.getId();

		Product product = new Product();
		product.update(1000, "상품1", "설명");
		ProductOption option = new ProductOption("단품", INITIAL_STOCK, 0);
		product.addOption(option);
		productId = productRepository.save(product).getId();
		optionId = option.getId();
	}

	@AfterEach
	protected void cleanUp() {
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

	protected Orders prepareOrder() {
		OrderCreateRequestDTO dto = new OrderCreateRequestDTO();
		dto.setName("홍길동");
		dto.setPhone("01012345678");
		dto.setAddress("서울");
		dto.setAddressDetail("어딘가");
		dto.setOrderType(OrderType.BUY_NOW);
		dto.setProductId(productId);
		dto.setOptionId(optionId);
		dto.setQuantity(1);
		return orderCommandService.prepareOrder(user, dto);
	}

	// 결제 확정까지 끝난 주문(취소 테스트의 시작점). 승인 응답을 200으로 바꿔 둔다
	protected Orders paidOrder() {
		stubFor(post(urlEqualTo("/v1/payments/confirm"))
			.willReturn(aResponse()
				.withStatus(200)
				.withHeader("Content-Type", "application/json")
				.withBody("""
					{ "status": "DONE", "method": "카드", "approvedAt": "2026-01-03T01:23:45+09:00" }
					""")));
		Orders order = prepareOrder();
		OrderStatus status = paymentFacade.confirm(
			new PayConfirmDTO("pk-" + UUID.randomUUID(), order.getOrderNumber(), order.getFinalPrice()), userId);
		assertThat(status).as("준비: 결제 확정").isEqualTo(OrderStatus.PAID);
		return order;
	}

	protected String paymentKeyOf(Orders order) {
		return paymentRepository.findByOrderId(order.getId()).orElseThrow().getPaymentKey();
	}

	protected String cancelUrlOf(Orders order) {
		return "/v1/payments/" + paymentKeyOf(order) + "/cancel";
	}

	protected void stubCancel(Orders order, int status, String body) {
		stubFor(post(urlEqualTo(cancelUrlOf(order)))
			.willReturn(aResponse()
				.withStatus(status)
				.withHeader("Content-Type", "application/json")
				.withBody(body)));
	}

	protected int stock() {
		return productOptionRepository.findById(optionId).orElseThrow().getStock();
	}

	protected OrderStatus statusOf(Orders order) {
		return orderRepository.findByOrderNumber(order.getOrderNumber()).orElseThrow().getOrderStatus();
	}

	// 보정 스케줄러의 시간 조건(PENDING이 된 지 1분)을 만든다
	protected void markUpdatedAt(Orders order, LocalDateTime updatedAt) {
		jdbcTemplate.update("update orders set updated_at = ? where order_number = ?",
			updatedAt, order.getOrderNumber());
	}
}
