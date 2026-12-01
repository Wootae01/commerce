package com.commerce.cart.presentation.dto;

import java.util.List;
import com.commerce.cart.application.row.CartProductDTO;

public record CartResponse(
	List<CartProductDTO> items,
	int productsTotal   // 선택된 상품 합계 (배송비 제외)
) {
}
