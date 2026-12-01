package com.commerce.user.infra;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.commerce.user.domain.User;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByUsername(String username);
}
