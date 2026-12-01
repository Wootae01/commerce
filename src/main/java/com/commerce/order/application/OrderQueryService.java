package com.commerce.order.application;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.commerce.order.application.dto.AdminOrderListResponseDTO;
import com.commerce.order.application.dto.AdminOrderSearchCond;
import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.global.domain.ApiException;
import com.commerce.order.domain.OrderProduct;
import com.commerce.order.domain.Orders;
import com.commerce.order.application.dto.OrderDetailResponseDTO;
import com.commerce.order.application.row.AdminOrderRow;
import com.commerce.order.application.row.OrderHeaderRow;
import com.commerce.order.application.row.OrderItemRow;
import com.commerce.order.application.dto.OrderProductResponseDTO;
import com.commerce.order.application.dto.OrderResponseDTO;
import com.commerce.order.domain.OrderProductRepository;
import com.commerce.order.domain.OrderRepository;
import com.commerce.product.application.ProductQueryService;
import com.commerce.user.domain.User;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 주문 조회. 구매자 주문 목록·상세, 내 주문 찾기·옵션별 수량(결제가 씀), 관리자 주문 목록을 맡는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class OrderQueryService {

	private final OrderRepository orderRepository;
	private final OrderProductRepository orderProductRepository;
	private final OrderQueryRepository orderQueryRepository;
	private final ProductQueryService productQueryService;
	private final OrderMapper orderMapper;
	private final PaymentInfoReader paymentInfoReader;

	@Value("${app.image.default-path}")
	private String imageDefaultPath;

	// 주문 리스트 반환
	public Page<OrderResponseDTO> findOrderList(User user, Pageable pageable) {

		// 주문 단위 페이징
		Page<OrderHeaderRow> orderHeaders = orderQueryRepository.findOrderHeaders(user, pageable);
		List<OrderHeaderRow> headers = orderHeaders.getContent();
		if (headers.isEmpty()) {
			return new PageImpl<>(List.of(), pageable, orderHeaders.getTotalElements());
		}

		// 주문 아이템 조회
		List<Long> orderIds = headers.stream()
			.map(OrderHeaderRow::orderId)
			.toList();

		List<OrderItemRow> orderItemRows = orderQueryRepository.findOrderItemsByOrderIds(orderIds);


		// 이미지 조회
		List<Long> productIds = orderItemRows.stream()
			.map(OrderItemRow::productId)
			.distinct()
			.toList();

		// productId -> mainImageUrl
		Map<Long, String> mainUrlByProductId = productQueryService.findMainImageUrls(productIds);

		//  orderId -> OrderResponseDTO. 헤더 기준으로 먼저 만들어 순서 보장
		Map<Long, OrderResponseDTO> byOrderId = new LinkedHashMap<>();
		for (OrderHeaderRow h : orderHeaders) {
			byOrderId.put(
				h.orderId(),
				new OrderResponseDTO(
					h.orderNumber(),
					h.orderDate(),
					h.orderStatus(),
					new ArrayList<>(),
					h.finalPrice()
				)
			);
		}

		// 아이템 붙이기
		for (OrderItemRow r : orderItemRows) {
			OrderResponseDTO orderDto = byOrderId.get(r.orderId());
			if (orderDto == null) continue;

			String imageUrl = mainUrlByProductId.getOrDefault(r.productId(), imageDefaultPath);

			orderDto.getProductDTOS().add(
				new OrderProductResponseDTO(
					r.productId(),
					r.productName(),
					r.optionName(),
					r.quantity(),
					r.price(),
					imageUrl
				)
			);
		}
		List<OrderResponseDTO> result = new ArrayList<>(byOrderId.values());

		return new PageImpl<>(result, pageable, orderHeaders.getTotalElements());
	}

	// 관리자 주문 검색. 결제 수단은 결제 쪽에서 한 페이지 분을 한 번에 받아 붙인다
	public Page<AdminOrderListResponseDTO> getOrderList(AdminOrderSearchCond cond, Pageable pageable) {
		LocalDateTime start = null;
		LocalDateTime end = null;
		if (cond.getStartDate() != null) {
			start = cond.getStartDate().atTime(LocalTime.MIN);
		}
		if (cond.getEndDate() != null) {
			end = cond.getEndDate().atTime(LocalTime.MAX);
		}
		Page<AdminOrderRow> rows = orderQueryRepository.searchAdminOrders(cond.getKeyword(), start, end,
			cond.getOrderStatus(), pageable);
		Map<Long, PaymentInfoReader.PaymentInfo> paymentInfos = paymentInfoReader.findByOrderIds(
			rows.map(AdminOrderRow::orderId).getContent());
		return rows.map(row -> AdminOrderListResponseDTO.from(row, paymentInfos.get(row.orderId()).paymentMethod()));
	}

	// 타인의 주문번호로 요청하는 경우를 막기 위해 주문 소유자를 검증한다.
	// 남의 주문도 없는 주문과 같은 응답을 줘서 주문번호가 있는지 알 수 없게 한다. 구별은 경고 로그로만 한다.
	public Orders findMyOrder(String orderNumber, Long userId) {
		Orders order = orderRepository.findByOrderNumber(orderNumber)
			.orElseThrow(() -> new ApiException(GeneralResponseCode.ORDER_NOT_FOUND));
		if (!order.getUser().getId().equals(userId)) {
			log.warn("본인 주문이 아닙니다. orderNumber={}, orderUserId={}, userId={}", orderNumber,
				order.getUser().getId(), userId);
			throw new ApiException(GeneralResponseCode.ORDER_NOT_FOUND);
		}
		return order;
	}

	/**
	 * 주문의 옵션별 수량. 재고 차감·복원에 쓴다. 같은 옵션이 여러 줄이면 수량을 합친다.
	 * @return 옵션 id → 수량
	 */
	public Map<Long, Integer> findQuantityByOptionId(Long orderId) {
		List<OrderProduct> orderProducts = orderProductRepository.findOrderProductByOrderIdWithProduct(orderId);
		return orderProducts.stream()
			.collect(Collectors.groupingBy(
				op -> op.getProductOption().getId(),
				Collectors.summingInt(OrderProduct::getQuantity)
			));
	}

	// 구매자 주문 상세(화면·API)
	public OrderDetailResponseDTO getMyOrderDetail(String orderNumber, User user) {
		Orders order = findMyOrder(orderNumber, user.getId());
		PaymentInfoReader.PaymentInfo paymentInfo = paymentInfoReader.findByOrderId(order.getId());
		return orderMapper.toOrderDetailResponseDTO(order, paymentInfo, user);
	}
}
