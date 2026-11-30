package com.commerce.common.exception;

import org.springframework.http.HttpStatus;

import com.commerce.common.code.ApiResponseCode;

import lombok.Getter;

@Getter
public class ApiException extends RuntimeException {
	private final ApiResponseCode responseCode;

	public ApiException(ApiResponseCode responseCode) {
		this(responseCode, responseCode.getMessage());
	}

	public ApiException(ApiResponseCode responseCode, String message) {
		super(message);
		this.responseCode = responseCode;
	}

	public HttpStatus getStatus() {
		return responseCode.getStatus();
	}

	// 응답에 담아 사용자에게 보여줄 문장. 외부 서비스가 준 사유를 보여줘야 하는 예외는 바꿔 쓴다
	public String userMessage() {
		return getMessage();
	}
}
