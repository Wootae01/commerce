package com.commerce.cart.application;

import java.util.List;
import java.util.Optional;

import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.global.domain.ApiException;
import com.commerce.product.application.ProductImageUtil;
import com.commerce.product.domain.ProductOption;
import com.commerce.product.application.ProductQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.commerce.cart.domain.Cart;
import com.commerce.cart.domain.CartProduct;
import com.commerce.product.domain.Product;
import com.commerce.user.domain.User;
import com.commerce.cart.application.row.CartProductDTO;
import com.commerce.cart.domain.CartProductRepository;
import com.commerce.cart.domain.CartRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CartService {
	private final CartRepository cartRepository;
	private final CartProductRepository cartProductRepository;
	private final CartQueryRepository cartQueryRepository;
	private final ProductQueryService productQueryService;
	private final ProductImageUtil productImageUtil;

	@Transactional(readOnly = true)
	public List<CartProductDTO> getCartProductDTOS(Long cartId) {
		List<CartProductDTO> cartRows = cartQueryRepository.findCartRows(cartId);
		for (CartProductDTO cartRow : cartRows) {

			String imageUrl = productImageUtil.getImageUrl(cartRow.getMainImageUrl());
			cartRow.setMainImageUrl(imageUrl);
		}
		return cartRows;
	}

	@Transactional
	public Cart getCart(User user) {
		Optional<Cart> optional = cartRepository.findByUser(user);
		// 카트 존재하지 않으면 새로 생성
		if (optional.isEmpty()) {
			Cart cart = new Cart(user);

			return cartRepository.save(cart);
		} else {
			return optional.get();
		}
	}

	@Transactional(readOnly = true)
	public List<CartProduct> getSelectedProduct(User user) {
		return cartProductRepository.findCheckedByUser(user);
	}

	@Transactional
	public void addCart(User user, Long productId, Long productOptionId, int quantity) {
		Product product = productQueryService.findById(productId);
		ProductOption productOption = productQueryService.resolveOption(productId, productOptionId);

		Cart cart = cartRepository.findByUser(user)
			.orElseGet(() -> new Cart(user));

		// 같은 옵션이면 담으려는 수량만큼 증가 (옵션은 한 상품에만 속한다)
		List<CartProduct> cartProducts = cartProductRepository.findByCartIdWithProductAndOption(cart.getId());
		for (CartProduct cartProduct : cartProducts) {
			if (cartProduct.getProductOption().getId().equals(productOption.getId())) {
				cartProduct.addQuantity(quantity);
				cartProductRepository.save(cartProduct);
				return;
			}
		}

		// 장바구니에 새 상품 등록
		CartProduct cartProduct = new CartProduct(cart, product, productOption, quantity, false);
		cart.addProduct(cartProduct);

		cartRepository.save(cart);
	}

	@Transactional
	public void addProductQuantity(User user, Long cartProductId, int quantity) {
		CartProduct cartProduct = findMyCartProduct(cartProductId, user.getId());

		cartProduct.setQuantity(quantity);
		cartProductRepository.save(cartProduct);
	}

	@Transactional
	public void updateSelection(User user, Long cartProductId, boolean checked) {
		CartProduct cartProduct = findMyCartProduct(cartProductId, user.getId());

		cartProduct.setIsChecked(checked);
		cartProductRepository.save(cartProduct);
	}

	@Transactional
	public void deleteProduct(User user, Long cartProductId) {
		CartProduct cartProduct = findMyCartProduct(cartProductId, user.getId());

		cartProduct.softDelete(user.getUsername());
		cartProductRepository.save(cartProduct);
	}

	// 다른 사용자의 장바구니 상품 ID로 요청하는 경우를 막기 위해 본인 장바구니에서만 조회한다.
	// 존재 여부를 노출하지 않도록 남의 상품도 404로 응답한다.
	private CartProduct findMyCartProduct(Long cartProductId, Long userId) {
		return cartProductRepository.findByIdAndUserId(cartProductId, userId)
			.orElseThrow(() -> new ApiException(GeneralResponseCode.CART_ITEM_NOT_FOUND));
	}

	@Transactional(readOnly = true)
	public int getProductsTotal(Long cartId) {
		List<CartProduct> cartProducts = cartProductRepository.findByCartIdWithProductAndOption(cartId);
		return getProductsTotal(cartProducts);
	}

	public int getProductsTotal(List<CartProduct> cartProducts) {
		return cartProducts.stream()
				.filter(CartProduct::isChecked)
				.mapToInt(cp -> cp.getQuantity() * cp.getUnitPrice())
				.sum();
	}
}
