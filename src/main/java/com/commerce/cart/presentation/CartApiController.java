package com.commerce.cart.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.commerce.cart.domain.Cart;
import com.commerce.cart.presentation.dto.CartAddRequest;
import com.commerce.cart.presentation.dto.CartResponse;
import com.commerce.cart.presentation.dto.CartUpdateRequest;
import com.commerce.cart.application.CartService;
import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.global.presentation.dto.GeneralResponse;
import com.commerce.user.application.CurrentUserService;
import com.commerce.user.domain.User;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/cart")
public class CartApiController {

	private final CartService cartService;
	private final CurrentUserService currentUserService;

	@GetMapping
	public ResponseEntity<GeneralResponse<CartResponse>> getCart() {
		User user = currentUserService.getCurrentUser();
		return GeneralResponse.toResponseEntity(GeneralResponseCode.OK, buildCartResponse(user));
	}

	// 같은 상품 + 같은 옵션이 이미 있으면 수량이 1 증가한다.
	@PostMapping("/items")
	public ResponseEntity<GeneralResponse<CartResponse>> addItem(@Valid @RequestBody CartAddRequest request) {
		User user = currentUserService.getCurrentUser();
		cartService.addCart(user, request.productId(), request.optionId(), request.quantity());
		return GeneralResponse.toResponseEntity(GeneralResponseCode.CREATED, buildCartResponse(user));
	}

	@PatchMapping("/items/{cartProductId}")
	public ResponseEntity<GeneralResponse<CartResponse>> updateItem(@PathVariable Long cartProductId,
		@Valid @RequestBody CartUpdateRequest request) {

		User user = currentUserService.getCurrentUser();
		if (request.quantity() != null) {
			cartService.addProductQuantity(user, cartProductId, request.quantity());
		}
		if (request.checked() != null) {
			cartService.updateSelection(user, cartProductId, request.checked());
		}
		return GeneralResponse.toResponseEntity(GeneralResponseCode.OK, buildCartResponse(user));
	}

	@DeleteMapping("/items/{cartProductId}")
	public ResponseEntity<GeneralResponse<CartResponse>> deleteItem(@PathVariable Long cartProductId) {
		User user = currentUserService.getCurrentUser();
		cartService.deleteProduct(user, cartProductId);
		return GeneralResponse.toResponseEntity(GeneralResponseCode.OK, buildCartResponse(user));
	}

	// 변경 후 화면을 다시 그릴 수 있도록 장바구니 전체를 돌려준다.
	private CartResponse buildCartResponse(User user) {
		Cart cart = cartService.getCart(user);
		return new CartResponse(cartService.getCartProductDTOS(cart.getId()), cartService.getProductsTotal(cart.getId()));
	}
}
