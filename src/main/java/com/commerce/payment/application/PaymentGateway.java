package com.commerce.payment.application;

import com.commerce.payment.application.dto.PayConfirmDTO;

/**
 * 결제 대행(PG) 연동. 구현은 infra(TossPaymentClient)에 있다.
 * 주문번호를 멱등키로 보내서, 같은 요청을 다시 보내도 승인·취소가 두 번 일어나지 않는다.
 * PG가 오류 응답을 주면 PgApiException, 응답을 받지 못하면 PgConnectionException을 던진다.
 */
public interface PaymentGateway {

	PgPayment confirm(PayConfirmDTO req);

	PgPayment getPayment(String paymentKey);

	PgPayment cancel(String paymentKey, String orderNumber, String cancelReason);
}
