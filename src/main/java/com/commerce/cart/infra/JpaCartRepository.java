package com.commerce.cart.infra;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.commerce.cart.domain.Cart;
import com.commerce.cart.domain.CartRepository;
import com.commerce.user.domain.User;

// domain CartRepository의 구현
public interface JpaCartRepository extends JpaRepository<Cart, Long>, CartRepository {

	// JpaRepository와 domain에 같은 메서드가 있어 Jpa 타입으로 부르면 모호하다. 여기서 하나로 합친다
	@Override
	Cart save(Cart cart);

	@Override
	Optional<Cart> findByUser(User user);
}
