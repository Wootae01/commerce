package com.commerce.payment.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.commerce.global.domain.ApiResponseCode;
import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.global.presentation.dto.GeneralResponse;
import com.commerce.order.domain.OrderStatus;
import com.commerce.user.application.CurrentUserService;
import com.commerce.payment.application.dto.PayConfirmDTO;
import com.commerce.payment.application.dto.PaySuccessDTO;
import com.commerce.payment.application.PaymentFacade;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/payments")
public class PaymentApiController {

	private final PaymentFacade paymentFacade;
	private final CurrentUserService currentUserService;

	// 토스 결제창에서 돌아온 뒤 결제 승인
	@PostMapping("/confirm")
	// 성공·확인 중이면 GeneralResponse<PaySuccessDTO>, 결제 실패면 ErrorResponse
	public ResponseEntity<?> confirm(@RequestBody PayConfirmDTO request) {
		log.info("confirm req: orderId={}, paymentKey={}, amount={}",
			request.getOrderId(), request.getPaymentKey(), request.getAmount());
		Long userId = currentUserService.getCurrentUser().getId();
		OrderStatus status = paymentFacade.confirm(request, userId);

		ApiResponseCode code = PayConfirmResponseCode.from(status);
		PaySuccessDTO result = paymentFacade.getPaymentResult(request.getOrderId(), userId);
		if (code.getStatus().isError()) {
			return PayConfirmResponseCode.failed(code, result);
		}

		return GeneralResponse.toResponseEntity(code, result);
	}

	// 결제 결과 조회
	@GetMapping("/{orderNumber}")
	public ResponseEntity<GeneralResponse<PaySuccessDTO>> getPayment(@PathVariable String orderNumber) {
		Long userId = currentUserService.getCurrentUser().getId();
		return GeneralResponse.toResponseEntity(GeneralResponseCode.OK, paymentFacade.getPaymentResult(orderNumber, userId));
	}
}
