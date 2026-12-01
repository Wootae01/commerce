package com.commerce.global.application;

import java.util.Optional;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;

import com.commerce.global.domain.LoginPrincipal;

/**
 * DB 조회 없이 SecurityContext의 principal에서 로그인 username만 꺼낸다.
 * 감사 필드(createdBy 등)와 soft delete의 deletedBy에 쓴다. 사용자 엔티티가 필요하면 user의 CurrentUserService를 쓴다.
 */
public final class CurrentUsername {

	private CurrentUsername() {
	}

	// 로그인 전이면 비어 있다
	public static Optional<String> find() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || auth instanceof AnonymousAuthenticationToken || !auth.isAuthenticated()) {
			return Optional.empty();
		}
		return Optional.of(extract(auth));
	}

	// 로그인 전이면 AuthenticationCredentialsNotFoundException
	public static String get() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || auth instanceof AnonymousAuthenticationToken) {
			throw new AuthenticationCredentialsNotFoundException("로그인 상태가 아닙니다.");
		}
		return extract(auth);
	}

	private static String extract(Authentication auth) {
		Object principal = auth.getPrincipal();

		if (principal instanceof LoginPrincipal loginPrincipal) {
			return loginPrincipal.getUsername();
		} else if (principal instanceof UserDetails userDetails) {
			return userDetails.getUsername();
		}
		throw new IllegalStateException("지원하지 않는 principal 타입: " + principal.getClass());
	}
}
