package com.commerce.global.domain;

import org.springframework.http.HttpStatus;

public interface ApiResponseCode {
	HttpStatus getStatus();

	String getMessage();
}
