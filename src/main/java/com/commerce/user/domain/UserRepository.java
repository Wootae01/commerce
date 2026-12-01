package com.commerce.user.domain;

import java.util.Optional;

/**
 * 사용자 저장소. 구현은 infra의 Spring Data 인터페이스(JpaUserRepository)다.
 */
public interface UserRepository {

	User save(User user);

	Optional<User> findByUsername(String username);
}
