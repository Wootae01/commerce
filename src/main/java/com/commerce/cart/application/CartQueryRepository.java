package com.commerce.cart.application;

import java.util.List;

import com.commerce.cart.application.row.CartProductDTO;

/**
 * 장바구니 화면용 조회. 구현은 infra의 Spring Data 인터페이스(JpaCartQueryRepository)다.
 */
public interface CartQueryRepository {

	// 장바구니 화면 줄. 삭제되지 않은 장바구니 상품 중 상품과 옵션이 판매 중인 것만
	List<CartProductDTO> findCartRows(Long cartId);
}
