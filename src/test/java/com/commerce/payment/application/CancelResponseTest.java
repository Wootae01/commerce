package com.commerce.payment.application;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.commerce.order.domain.Orders;
import com.github.tomakehurst.wiremock.http.Fault;

/**
 * 주문 취소 API(/api/orders/{orderNumber}/cancel)의 응답.
 * 결과를 모르면(취소 처리 중) 실패가 아니라 처리 중으로 알린다.
 */
class CancelResponseTest extends PaymentIntegrationTestSupport {

	@Autowired WebApplicationContext context;
	MockMvc mockMvc;

	// @AutoConfigureMockMvc를 쓰면 컨텍스트가 하나 더 생겨 테스트 MySQL의 max_connections를 넘는다
	@BeforeEach
	void setUpMockMvc() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	@Test
	@DisplayName("API: 취소 결과를 모르면 202와 취소 처리 중 상태를 돌려준다")
	void api_unknown_accepted() throws Exception {
		// given
		Orders order = paidOrder();
		stubConnectionLost(order);

		// when then
		mockMvc.perform(post("/api/orders/{orderNumber}/cancel", order.getOrderNumber())
				.with(user("username"))
				.with(csrf()))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.status").value(202))
			.andExpect(jsonPath("$.data.orderStatus").value("CANCEL_REQUESTED"));
	}

	@Test
	@DisplayName("API: 취소가 끝나면 200과 취소 완료 상태·환불 금액을 돌려준다")
	void api_canceled_ok() throws Exception {
		// given
		Orders order = paidOrder();
		stubCancel(order, 200, "{ \"status\": \"CANCELED\", \"method\": \"카드\" }");

		// when then
		mockMvc.perform(post("/api/orders/{orderNumber}/cancel", order.getOrderNumber())
				.with(user("username"))
				.with(csrf()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.orderStatus").value("CANCELED"))
			.andExpect(jsonPath("$.data.cancelAmount").value(order.getFinalPrice()));
	}

	@Test
	@DisplayName("API: 토스가 취소를 거절하면 우리 기본 문장 대신 토스가 준 거절 사유로 응답한다")
	void api_rejected_tossMessage() throws Exception {
		// given
		Orders order = paidOrder();
		stubCancel(order, 403, "{ \"code\": \"NOT_CANCELABLE_PAYMENT\", \"message\": \"취소 할 수 없는 결제 입니다.\" }");

		// when then
		mockMvc.perform(post("/api/orders/{orderNumber}/cancel", order.getOrderNumber())
				.with(user("username"))
				.with(csrf()))
			.andExpect(status().isBadGateway())
			.andExpect(jsonPath("$.message").value("취소 할 수 없는 결제 입니다."));
	}

	@Test
	@DisplayName("API: 토스가 거절하면서 문장을 주지 않으면 우리 기본 문장으로 응답한다")
	void api_rejectedWithoutMessage_defaultMessage() throws Exception {
		// given
		Orders order = paidOrder();
		stubCancel(order, 403, "");

		// when then
		mockMvc.perform(post("/api/orders/{orderNumber}/cancel", order.getOrderNumber())
				.with(user("username"))
				.with(csrf()))
			.andExpect(status().isBadGateway())
			.andExpect(jsonPath("$.message").value("결제 취소에 실패했습니다."));
	}

	private void stubConnectionLost(Orders order) {
		stubFor(post(urlEqualTo(cancelUrlOf(order)))
			.willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
	}
}
