package com.commerce.cart.domain;

import java.util.List;
import java.util.Optional;

import com.commerce.user.domain.User;

/**
 * 장바구니 상품 저장소. 화면용 조회는 {@code CartQueryRepository}(application)에 둔다.
 * 구현은 infra의 Spring Data 인터페이스(JpaCartProductRepository)다. 삭제된 장바구니 상품은 꺼내지 않는다.
 */
public interface CartProductRepository {

	CartProduct save(CartProduct cartProduct);

	// 본인 장바구니에 담긴 상품만 꺼낸다
	Optional<CartProduct> findByIdAndUserId(Long id, Long userId);

	// 주문 생성용. 상품·옵션이 삭제되었는지는 주문 쪽에서 검증해 알려준다
	List<CartProduct> findAllByIdWithProductAndUserId(List<Long> cartProductIds, Long userId);

	// 상품·옵션이 판매 중인 것만
	List<CartProduct> findByCartIdWithProductAndOption(Long cartId);

	// 선택한 것 중 상품·옵션이 판매 중인 것만
	List<CartProduct> findCheckedByUser(User user);

	// 본인 장바구니 상품만 soft delete한다. 지운 개수를 돌려준다
	int deleteSelectedFromUserCart(List<Long> ids, Long userId, String deletedBy);
}
