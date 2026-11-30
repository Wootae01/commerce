package com.commerce.security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.commerce.config.SecurityOnlyTest;

import jakarta.servlet.http.Cookie;

/**
 * local에서는 화면 없이 /api만으로 개발용 계정에 로그인할 수 있다(k6·React 개발용).
 * CSRF 토큰은 다른 /api 요청처럼 XSRF-TOKEN 쿠키로 받아 X-XSRF-TOKEN 헤더로 보낸다.
 */
@SecurityOnlyTest
@ActiveProfiles("local")
class LocalApiLoginTest {

	private static final String API_CSRF_COOKIE = "XSRF-TOKEN";
	private static final String API_CSRF_HEADER = "X-XSRF-TOKEN";

	@Autowired WebApplicationContext context;
	MockMvc mockMvc;

	@BeforeEach
	void setUpMockMvc() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	@Test
	@DisplayName("쿠키로 받은 CSRF 토큰을 헤더에 담아 로그인하면 204와 로그인 세션, 새 CSRF 쿠키를 준다")
	void apiLogin_success_noContent() throws Exception {
		Cookie token = issueApiCsrfCookie();

		Cookie[] cookies = mockMvc.perform(login("user1", "password!").cookie(token).header(API_CSRF_HEADER, token.getValue()))
			.andExpect(status().isNoContent())
			.andExpect(authenticated().withUsername("user1"))
			.andReturn().getResponse().getCookies();

		// 로그인하면 토큰이 바뀐다. 응답의 마지막 XSRF-TOKEN 쿠키가 브라우저(k6)에 남는 값이다
		Cookie renewed = lastCookie(cookies, API_CSRF_COOKIE);
		assertThat(renewed.getValue()).isNotBlank().isNotEqualTo(token.getValue());
	}

	private static Cookie lastCookie(Cookie[] cookies, String name) {
		Cookie found = null;
		for (Cookie c : cookies) {
			if (c.getName().equals(name)) {
				found = c;
			}
		}
		assertThat(found).as("응답에 %s 쿠키가 있다", name).isNotNull();
		return found;
	}

	@Test
	@DisplayName("비밀번호가 틀리면 로그인 화면으로 보내지 않고 401 JSON으로 답한다")
	void apiLogin_wrongPassword_unauthorized() throws Exception {
		Cookie token = issueApiCsrfCookie();

		mockMvc.perform(login("user1", "wrong").cookie(token).header(API_CSRF_HEADER, token.getValue()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 올바르지 않습니다."))
			.andExpect(unauthenticated());
	}

	@Test
	@DisplayName("CSRF 토큰 없이 로그인하면 403 (다른 사이트가 로그인시키는 것을 막는다)")
	void apiLogin_withoutCsrf_forbidden() throws Exception {
		mockMvc.perform(login("user1", "password!"))
			.andExpect(status().isForbidden())
			.andExpect(unauthenticated());
	}

	private static MockHttpServletRequestBuilder login(String username, String password) {
		return post("/api/login").param("username", username).param("password", password);
	}

	// 상품 조회는 로그인 없이 열려 있다. 컨트롤러가 없어 404지만 쿠키는 내려온다
	private Cookie issueApiCsrfCookie() throws Exception {
		Cookie token = mockMvc.perform(get("/api/products"))
			.andReturn().getResponse().getCookie(API_CSRF_COOKIE);
		assertThat(token).isNotNull();
		return token;
	}
}
