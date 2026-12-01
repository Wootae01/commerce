package com.commerce.payment.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.commerce.global.presentation.dto.GeneralResponse;
import com.commerce.user.application.CurrentUserService;
import com.commerce.payment.application.dto.CancelResponseDTO;
import com.commerce.payment.application.PaymentFacade;

import lombok.RequiredArgsConstructor;

/**
 * 주문 취소 API. 주소는 주문 아래(/api/orders)지만 결제 취소까지 진행하므로 payment에 둔다.
 * 주문 모듈이 결제 모듈을 모르게 하려는 것이다(order → payment 의존을 끊는다).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/orders")
public class PaymentCancelApiController {

	private final PaymentFacade paymentFacade;
	private final CurrentUserService currentUserService;

	// 결제한 주문이면 토스 결제 취소까지 진행한다. 200 취소 완료, 202 취소 처리 중
	@PostMapping("/{orderNumber}/cancel")
	public ResponseEntity<GeneralResponse<CancelResponseDTO>> cancelOrder(@PathVariable String orderNumber) {
		Long userId = currentUserService.getCurrentUser().getId();
		CancelResponseDTO result = paymentFacade.cancel(orderNumber, userId);
		return GeneralResponse.toResponseEntity(CancelResponseCode.from(result.getOrderStatus()), result);
	}
}
