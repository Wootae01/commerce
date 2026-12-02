package com.commerce.payment.application;

import org.springframework.stereotype.Service;

import com.commerce.order.domain.OrderStatus;
import com.commerce.payment.application.dto.PayConfirmDTO;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 멱등키(주문번호)로 PG에 승인을 요청하고, 결과를 분류해 주문에 반영한다.
 * 확정 요청(응답을 모르면 1번 재요청)과 보정 스케줄러가 같은 분류를 쓴다.
 *
 * <pre>
 * 승인 요청 결과                         처리
 * 성공                                   PAID
 * PROCESSING(같은 키 처리 중)            PENDING 유지
 * RESULT_UNKNOWN·통신 실패               결제 조회 → 다른 주문의 결제(주문번호·금액이 다름): PENDING + 에러 로그
 *                                        / APPROVED: PAID / FAILED: 결제 실패
 *                                        / IN_PROGRESS: PENDING / UNKNOWN: PENDING + 에러 로그 / 조회 실패: PENDING
 * REJECTED(거절·만료 등)                 재고 복원 + PAYMENT_FAILED
 * </pre>
 * PG 응답을 위 분류로 바꾸는 표는 구현(infra)에 있다.
 * 주문은 PG가 승인·실패를 확실히 알려 줄 때만 바꾸고, 결과를 모르면 재고를 차감한 채 PAYMENT_PENDING으로 둔다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentApprovalService {

	private final PaymentGateway paymentGateway;
	private final PaymentTxService paymentTxService;

	// PAYMENT_PENDING 주문의 승인을 요청하고 반영한 뒤 주문 상태를 돌려준다(다른 요청이 먼저 반영했으면 그 상태)
	// 응답을 모르면(끊김·타임아웃·5xx) 같은 키로 최대 maxRetries번 다시 요청한다
	public ApprovalResult approve(PayConfirmDTO req, int maxRetries) {
		long startTime = System.currentTimeMillis();
		PgPayment pgPayment;
		try {
			pgPayment = requestWithRetry(req, maxRetries);
		} catch (PgApiException e) {
			switch (e.getKind()) {
				case PROCESSING -> {
					log.warn("같은 멱등키의 승인을 PG가 처리 중, PENDING 유지: orderId={}", req.getOrderId());
					return new ApprovalResult(OrderStatus.PAYMENT_PENDING, false);
				}
				case RESULT_UNKNOWN -> {
					return new ApprovalResult(checkByPaymentQuery(req), isUnreachable(e));
				}
				default -> {
					// PG가 거절·만료 등을 명시적으로 알려 줌
					FailureReason reason = FailureReason.ofPgError(e.getPgCode(), e.getPgMessage());
					return new ApprovalResult(paymentTxService.applyPaymentFailure(req.getOrderId(), reason), false);
				}
			}
		} catch (Exception e) {
			// 네트워크 오류, 응답 해석 실패 등. PG에서는 승인됐을 수 있으므로 결제 실패로 두지 않는다
			log.warn("승인 결과 모름: orderId={}", req.getOrderId(), e);
			return new ApprovalResult(checkByPaymentQuery(req), isUnreachable(e));
		}
		log.info("request pg duration in confirm: {}", System.currentTimeMillis() - startTime);

		// 장바구니 삭제, 결제 일시, 상태 변경
		return new ApprovalResult(paymentTxService.applyPaymentSuccess(req.getOrderId(), pgPayment), false);
	}

	// PG는 같은 멱등키의 승인을 한 번만 처리하고 같은 응답을 돌려주므로, 다시 요청해도 이중 승인이 생기지 않는다
	// 재요청할 수 없는 실패이거나 재요청을 다 쓰면 예외를 그대로 던져 approve가 분류한다
	private PgPayment requestWithRetry(PayConfirmDTO req, int maxRetries) {
		for (int retry = 0; ; retry++) {
			try {
				return paymentGateway.confirm(req);

				// 응답을 못받거나 5xx 에러를 받은 경우
			} catch (PgConnectionException | PgApiException e) {
				if (!isUnreachable(e) || retry >= maxRetries) {
					throw e;
				}
				log.warn("승인 응답 모름, 같은 멱등키로 재요청({}/{}): orderId={}, cause={}",
					retry + 1, maxRetries, req.getOrderId(), e.toString());
			}
		}
	}

	// PG와 통신하지 못함(네트워크 오류·타임아웃·5xx). 결과를 모르므로 같은 멱등키로 다시 요청할 수 있다
	private boolean isUnreachable(Exception e) {
		return e instanceof PgConnectionException
			|| (e instanceof PgApiException pgError && pgError.isUnreachable());
	}

	// 주문번호와 금액이 모두 같아야 이 주문의 결제다. PG가 값을 주지 않았으면 확인할 수 없으므로 아니라고 본다
	private static boolean isPaymentOf(PayConfirmDTO req, PgPayment payment) {
		return req.getOrderId().equals(payment.orderNumber())
			&& payment.amount() != null && payment.amount() == req.getAmount();
	}

	// PG 결제 조회로 결과를 확인한다
	private OrderStatus checkByPaymentQuery(PayConfirmDTO req) {
		log.warn("승인 결과 모름, PG 결제 상태 조회: orderId={}", req.getOrderId());
		PgPayment payment;
		try {
			payment = paymentGateway.getPayment(req.getPaymentKey());
		} catch (Exception e) {
			log.warn("PG 조회 실패, PENDING 유지: orderId={}", req.getOrderId(), e);
			return OrderStatus.PAYMENT_PENDING;
		}

		// 결제 키는 사용자가 확정 요청으로 보낸 값이라 다른 주문의 결제일 수 있다. 이 주문의 결제일 때만 반영한다.
		// 다르면 PENDING으로 둔다. 이 키로 이 주문을 승인하는 건 PG가 거절하므로, 보정 스케줄러의 재승인으로 결제 실패가 된다
		if (!isPaymentOf(req, payment)) {
			log.error("조회한 결제가 이 주문의 결제가 아님, PENDING 유지: orderId={}, pgOrderId={}, amount={}, pgAmount={}",
				req.getOrderId(), payment.orderNumber(), req.getAmount(), payment.amount());
			return OrderStatus.PAYMENT_PENDING;
		}

		switch (payment.status()) {
			case APPROVED -> {
				log.info("PG 결제 확인됨, 승인 처리: orderId={}", req.getOrderId());
				return paymentTxService.applyPaymentSuccess(req.getOrderId(), payment);
			}
			case FAILED -> {
				log.info("PG 결제 실패 확인, 재고 복원: orderId={}, status={}", req.getOrderId(), payment.rawStatus());
				return paymentTxService.applyPaymentFailure(req.getOrderId(), payment.failure());
			}
			case IN_PROGRESS -> {
				log.info("PG 결제 처리 중, PENDING 유지: orderId={}, status={}", req.getOrderId(), payment.rawStatus());
				return OrderStatus.PAYMENT_PENDING;
			}
			default -> {
				// 가상계좌 입금 대기(미지원) 등. 사람이 확인해야 한다
				log.error("예상 밖 PG 결제 상태, PENDING 유지: orderId={}, status={}", req.getOrderId(), payment.rawStatus());
				return OrderStatus.PAYMENT_PENDING;
			}
		}
	}
}
