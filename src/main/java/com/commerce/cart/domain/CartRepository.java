package com.commerce.cart.domain;

import java.util.Optional;

import com.commerce.user.domain.User;

/**
 * 장바구니 저장소. 구현은 infra의 Spring Data 인터페이스(JpaCartRepository)다.
 */
public interface CartRepository {

	Cart save(Cart cart);

	Optional<Cart> findByUser(User user);
}
