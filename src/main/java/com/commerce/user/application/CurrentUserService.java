package com.commerce.user.application;

import org.springframework.stereotype.Service;

import com.commerce.global.application.CurrentUsername;
import com.commerce.global.domain.ApiException;
import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.user.domain.User;
import com.commerce.user.domain.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * 로그인한 사용자를 찾는다. 컨트롤러가 요청한 사람을 서비스에 넘길 때 쓴다.
 */
@Service
@RequiredArgsConstructor
public class CurrentUserService {

	private final UserRepository userRepository;

	public User getCurrentUser() {
		return userRepository.findByUsername(CurrentUsername.get())
			.orElseThrow(() -> new ApiException(GeneralResponseCode.USER_NOT_FOUND));
	}
}
