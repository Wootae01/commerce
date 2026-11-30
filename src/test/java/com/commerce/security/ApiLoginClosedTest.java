package com.commerce.security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.commerce.config.SecurityOnlyTest;

import jakarta.servlet.http.Cookie;

/**
 * /api 폼 로그인은 개발용 계정(user0~999, 같은 비밀번호)을 쓰므로 local에서만 열린다.
 * 배포 프로필(prod·dev)과 같은 체인을 쓰는 test 프로필로 확인한다.
 * csrf()는 같은 컨텍스트를 쓰는 다른 테스트의 CSRF 저장소를 바꿔 놓으므로 쓰지 않고 실제 쿠키 토큰을 보낸다.
 */
@SecurityOnlyTest
@ActiveProfiles("test")
class ApiLoginClosedTest {

	private static final String API_CSRF_COOKIE = "XSRF-TOKEN";

	@Autowired WebApplicationContext context;
	MockMvc mockMvc;

	@BeforeEach
	void setUpMockMvc() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	@Test
	@DisplayName("local이 아니면 /api/login으로 로그인되지 않는다")
	void apiLogin_notLocal_notAuthenticated() throws Exception {
		Cookie token = mockMvc.perform(get("/api/products"))
			.andReturn().getResponse().getCookie(API_CSRF_COOKIE);
		assertThat(token).isNotNull();

		mockMvc.perform(post("/api/login")
				.cookie(token)
				.header("X-XSRF-TOKEN", token.getValue())
				.param("username", "user1")
				.param("password", "password!"))
			.andExpect(unauthenticated());
	}
}
