package com.commerce.auth.presentation;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import com.commerce.global.domain.AuthResponseCode;
import com.commerce.global.presentation.dto.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * /api 폼 로그인(local 전용) 실패. 로그인 화면으로 보내는 대신 401 JSON으로 답한다.
 * 아이디가 없는지 비밀번호가 틀린지는 구분하지 않는다.
 */
public class ApiLoginFailureHandler implements AuthenticationFailureHandler {

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
		AuthenticationException exception) throws IOException {

		AuthResponseCode code = AuthResponseCode.LOGIN_FAILED;
		response.setStatus(code.getStatus().value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		OBJECT_MAPPER.writeValue(response.getWriter(),
			ErrorResponse.builder().status(code.getStatus().value()).message(code.getMessage()).build());
	}
}
