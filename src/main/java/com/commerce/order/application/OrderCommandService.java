package com.commerce.order.application;

import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.commerce.cart.domain.CartProduct;
import com.commerce.cart.infra.CartProductRepository;
import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.order.domain.OrderStatus;
import com.commerce.global.domain.ApiException;
import com.commerce.order.domain.Orders;
import com.commerce.order.domain.row.OrderCartProductRow;
import com.commerce.order.application.dto.OrderCreateRequestDTO;
import com.commerce.order.domain.row.OrderProductRow;
import com.commerce.order.infra.OrderCartProductJdbcRepository;
import com.commerce.order.infra.OrderProductJdbcRepository;
import com.commerce.order.infra.OrderRepository;
import com.commerce.product.domain.Product;
import com.commerce.product.domain.ProductOption;
import com.commerce.product.application.ProductQueryService;
import com.commerce.user.domain.User;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 주문 변경. 주문 만들기(장바구니·바로구매)와 관리자 배송 상태 변경을 맡는다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderCommandService {

	private final OrderRepository orderRepository;
	private final CartProductRepository cartProductRepository;
	private final ProductQueryService productQueryService;
	private final OrderProductJdbcRepository orderProductJdbcRepository;
	private final OrderCartProductJdbcRepository orderCartProductJdbcRepository;

	// 관리자 주문 상태 변경: 배송 흐름으로 한 단계씩만. 하나라도 허용되지 않으면 예외로 전부 롤백
	@Transactional
	public void changeStatus(List<Long> orderIds,OrderStatus status) {
		List<Orders> orders = orderRepository.findAllById(orderIds);
		for (Orders order : orders) {
			order.advanceDelivery(status);
		}
	}

	/**
	 * <p>바로구매와 장바구니 주문은 무엇을 몇 개 사는지 알아내는 입구만 다르고, 그 뒤(재고 확인·상품 합계·주문 이름·저장)는 같다.
	 * 장바구니 주문은 결제 후 장바구니에서 뺄 상품을 알 수 있게 장바구니 연결도 저장한다.
	 *
	 * <p>주문 상품·장바구니 연결은 JDBC batch로 넣으므로, 돌려준 주문 객체의 orderProducts·orderCartProducts는 비어 있다. 읽으면 안 된다.
	 *
	 * @param user 주문하는 사용자. 장바구니 주문은 이 사용자의 장바구니 상품만 주문할 수 있다.
	 */
	@Transactional
	public Orders prepareOrder(User user, OrderCreateRequestDTO dto) {
		return switch (dto.getOrderType()) {
			case CART -> {
				List<CartProduct> cartProducts = findOrderableCartProducts(dto.getCartProductIds(), user.getId());
				Orders order = saveOrder(dto, user, cartProducts.stream().map(OrderProductDraft::of).toList());
				saveCartLinks(order, cartProducts);
				yield order;
			}
			case BUY_NOW -> saveOrder(dto, user, List.of(buyNowDraft(dto)));
		};
	}

	// 장바구니 주문 입구: 본인 장바구니 상품만 조회하고, 요청한 ID 중 하나라도 빠지면 거부한다.
	// 담은 뒤 판매 중지된 상품·옵션은 조회되므로 공통 처리에서 거부한다.
	private List<CartProduct> findOrderableCartProducts(List<Long> cartProductIds, Long userId) {
		if (cartProductIds == null || cartProductIds.isEmpty()) {
			throw new ApiException(GeneralResponseCode.ORDER_EMPTY);
		}

		List<CartProduct> cartProducts = cartProductRepository.findAllByIdWithProductAndUserId(cartProductIds, userId);
		if (cartProducts.size() != cartProductIds.stream().distinct().count()) {
			throw new ApiException(GeneralResponseCode.CART_ITEM_NOT_FOUND);
		}
		return cartProducts;
	}

	// 바로구매 입구: 판매 중지된 상품·옵션이면 조회에서 거부된다.
	private OrderProductDraft buyNowDraft(OrderCreateRequestDTO dto) {
		if (dto.getProductId() == null || dto.getQuantity() < 1) {
			throw new ApiException(GeneralResponseCode.INVALID_REQUEST);
		}

		Product product = productQueryService.findById(dto.getProductId());
		ProductOption option = productQueryService.resolveOption(product.getId(), dto.getOptionId());
		return new OrderProductDraft(product, option, dto.getQuantity());
	}

	// 공통: 주문 가능 확인 → 상품 합계 → 주문 이름 → 주문 저장 → 주문 상품 저장
	private Orders saveOrder(OrderCreateRequestDTO dto, User user, List<OrderProductDraft> drafts) {
		for (OrderProductDraft draft : drafts) {
			validateOrderable(draft);
		}

		int productsTotal = drafts.stream().mapToInt(OrderProductDraft::lineTotal).sum();
		Orders order = orderRepository.saveAndFlush(Orders.createOrder(
			user, dto.getOrderType(), buildOrderName(drafts), productsTotal,
			dto.getName(), dto.getPhone(), dto.getAddress(), dto.getAddressDetail(), dto.getRequestNote()));

		List<OrderProductRow> rows = drafts.stream()
			.map(draft -> new OrderProductRow(order.getId(), draft.product().getId(), draft.option().getId(),
				draft.unitPrice(), draft.quantity()))
			.toList();
		try {
			orderProductJdbcRepository.batchInsert(rows);
		} catch (DataAccessException e) {
			log.error("주문 상품 batch insert 실패: orderId={}, productCount={}", order.getId(), rows.size(), e);
			throw new ApiException(GeneralResponseCode.ORDER_CREATE_FAILED);
		}
		return order;
	}

	// 장바구니 주문만: 결제 후 장바구니에서 뺄 상품을 기록한다.
	private void saveCartLinks(Orders order, List<CartProduct> cartProducts) {
		List<OrderCartProductRow> rows = cartProducts.stream()
			.map(cartProduct -> new OrderCartProductRow(order.getId(), cartProduct.getId()))
			.toList();
		try {
			orderCartProductJdbcRepository.batchInsert(rows);
		} catch (DataAccessException e) {
			log.error("장바구니 연결 batch insert 실패: orderId={}, cartProductCount={}", order.getId(), rows.size(), e);
			throw new ApiException(GeneralResponseCode.ORDER_CREATE_FAILED);
		}
	}

	// 주문 이름: 첫 상품명, 상품이 여럿이면 "첫 상품명 외 N건"
	private static String buildOrderName(List<OrderProductDraft> drafts) {
		String firstName = drafts.get(0).product().getName();
		int others = drafts.size() - 1;
		return others > 0 ? firstName + " 외 " + others + "건" : firstName;
	}

	// 저장 전 주문 상품: 어떤 상품의 어떤 옵션을 몇 개 사는지. 단가는 옵션에서 정한다.
	private record OrderProductDraft(Product product, ProductOption option, int quantity) {

		static OrderProductDraft of(CartProduct cartProduct) {
			return new OrderProductDraft(cartProduct.getProduct(), cartProduct.getProductOption(), cartProduct.getQuantity());
		}

		int unitPrice() {
			return option.getUnitPrice();
		}

		int lineTotal() {
			return unitPrice() * quantity;
		}
	}

	// 주문 상품마다 판매 중지 → 재고 순서로 확인한다. 여러 개면 앞 상품의 거절 이유로 거절한다.
	// 바로구매는 입구의 조회에서 판매 중지가 이미 걸러진다.
	private static void validateOrderable(OrderProductDraft draft) {
		if (draft.product().isDeleted()) {
			throw new ApiException(GeneralResponseCode.PRODUCT_NOT_FOUND);
		}
		if (draft.option().isDeleted()) {
			throw new ApiException(GeneralResponseCode.PRODUCT_OPTION_NOT_FOUND);
		}
		validateStock(draft.option(), draft.quantity());
	}

	private static void validateStock(ProductOption option, int quantity) {
		if (option.getStock() - quantity < 0) {
			throw new ApiException(GeneralResponseCode.PRODUCT_OUT_OF_STOCK, "재고가 부족합니다. (옵션: " + option.getName() + ")");
		}
	}

}
