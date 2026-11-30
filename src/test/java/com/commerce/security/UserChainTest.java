package com.commerce.security;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.commerce.config.SecurityOnlyTest;

/**
 * /api·/admin 밖의 경로. 사용자 화면은 React가 맡으므로(ADR 0002) 서버에는 네이버 로그인과 공개 경로만 남는다.
 * 컨트롤러가 없어서 보안 필터를 통과한 요청은 404가 된다.
 */
@SecurityOnlyTest
@ActiveProfiles("test")
class UserChainTest {

	@Autowired WebApplicationContext context;
	MockMvc mockMvc;

	@BeforeEach
	void setUpMockMvc() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	@Test
	@DisplayName("공개 경로가 아니면 로그인 화면으로 보내지 않고 401로 답한다 (보낼 서버 화면이 없다)")
	void notPublic_anonymous_unauthorized() throws Exception {
		mockMvc.perform(get("/cart"))
			.andExpect(status().isUnauthorized())
			.andExpect(header().doesNotExist("Location"));
	}

	@Test
	@DisplayName("Spring 기본 로그인 화면이 생기지 않는다")
	void defaultLoginPage_notGenerated() throws Exception {
		mockMvc.perform(get("/login"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("네이버 로그인이 실패하면 React 로그인 화면(/signin?error)으로 보낸다")
	void oauthLoginFailure_redirectsToReactSignIn() throws Exception {
		// 로그인을 시작하지 않고 콜백으로 바로 오면 저장된 인가 요청이 없어 실패한다
		mockMvc.perform(get("/login/oauth2/code/naver").param("code", "x").param("state", "y"))
			.andExpect(redirectedUrl("/signin?error"));
	}

	@Test
	@DisplayName("공개 경로(업로드 이미지)는 로그인 없이 보안 필터를 통과한다")
	void publicPath_passes() throws Exception {
		mockMvc.perform(get("/uploads/a.png"))
			.andExpect(status().isNotFound());
	}
}
