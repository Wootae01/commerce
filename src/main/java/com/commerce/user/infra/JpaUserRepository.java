package com.commerce.user.infra;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.commerce.user.domain.User;
import com.commerce.user.domain.UserRepository;

// domain UserRepository의 구현
public interface JpaUserRepository extends JpaRepository<User, Long>, UserRepository {

	// JpaRepository와 domain에 같은 메서드가 있어 Jpa 타입으로 부르면 모호하다. 여기서 하나로 합친다
	@Override
	User save(User user);

	@Override
	Optional<User> findByUsername(String username);
}
