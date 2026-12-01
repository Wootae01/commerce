package com.commerce.order.domain;

import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.global.domain.BaseUpdatableEntity;
import com.commerce.global.domain.ApiException;
import com.commerce.user.domain.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Orders extends BaseUpdatableEntity {

    @Id
    @Column(name = "order_id")
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String orderNumber;

    @JoinColumn(name = "user_id")
    @ManyToOne(fetch = FetchType.LAZY)
    private User user;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderProduct> orderProducts = new ArrayList<>();

    // 주문할 때 정한 배송비·결제 금액
    @Embedded
    private OrderAmount amount;

    private String orderName;
    private String receiverName;
    private String receiverAddress;
    private String orderAddressDetail;
    private String receiverPhone;
    private String requestNote;

    @Enumerated(EnumType.STRING)
    private OrderStatus orderStatus;

    @Enumerated(EnumType.STRING)
    private OrderType orderType;

    /**
     * 장바구니 주문일 때 연결된 CartProduct ID 목록.
     * 결제 승인 후 해당 장바구니 상품들을 삭제하는 데 사용한다.
     * BUY_NOW 주문에서는 비어 있다.
     */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
        name = "order_cart_product",
        joinColumns = @JoinColumn(name = "order_id")
    )
    @Column(name = "cart_product_id")
    private List<Long> cartProductIds = new ArrayList<>();

    /**
     * 보정 스케줄러가 이 주문을 마지막으로 처리한 시각. 다음 차례를 정하는 데 쓴다.
     * updated_at(PENDING이 된 시각)이 바뀌지 않도록 엔티티가 아니라 벌크 update로만 바꾼다
     * ({@link OrderRepository#markRecoveryAttempted}).
     */
    private LocalDateTime lastRecoveryAt;

    /**
     * 결제 완료(PAID)가 된 시각. 결제 성공을 반영할 때 결제 승인 시각으로 한 번만 적고, 취소돼도 지우지 않는다.
     * 판매 여부는 상태({@link OrderStatus#SOLD})로 거르고, 판매 기간은 이 시각으로 따진다.
     */
    private LocalDateTime paidAt;

    @Builder
    private Orders(User user, String orderName, OrderAmount amount, String receiverName, String receiverAddress, String orderNumber,
        String receiverPhone, String orderAddressDetail, String requestNote, OrderStatus orderStatus, OrderType orderType) {
        this.orderNumber = orderNumber;
        this.user = user;
        this.orderName = orderName;
        this.amount = amount;
        this.receiverName = receiverName;
        this.receiverAddress = receiverAddress;
        this.receiverPhone = receiverPhone;
        this.orderStatus = orderStatus;
        this.orderAddressDetail = orderAddressDetail;
        this.requestNote = requestNote;
        this.orderType = orderType;
    }

    /**
     * 결제 전 새 주문. READY로 시작하고, 주문번호를 새로 만들며, 상품 합계로 배송비·결제 금액을 정한다.
     * 주문 상품은 호출한 쪽이 따로 저장한다.
     */
    public static Orders createOrder(User user, OrderType orderType, String orderName, int productsTotal,
        String receiverName, String receiverPhone, String receiverAddress, String addressDetail, String requestNote) {
        return Orders.builder()
            .orderNumber(UUID.randomUUID().toString().replace("-", ""))
            .orderStatus(OrderStatus.READY)
            .orderType(orderType)
            .user(user)
            .orderName(orderName)
            .amount(OrderAmount.forNewOrder(productsTotal))
            .receiverName(receiverName)
            .receiverPhone(receiverPhone)
            .receiverAddress(receiverAddress)
            .orderAddressDetail(addressDetail)
            .requestNote(requestNote)
            .build();
    }

    // 결제 금액(상품 합계 + 배송비). 토스에 승인 요청하는 금액이다
    public int getFinalPrice() {
        return amount.finalPrice();
    }

    // 상품 합계: 주문 상품의 상품별 합계를 더한 값. 주문 상품에 이미 있는 값이라 따로 저장하지 않는다
    public int getProductsTotal() {
        return orderProducts.stream()
            .mapToInt(OrderProduct::getLineTotal)
            .sum();
    }

    // 결제 확정 시작: READY → PAYMENT_PENDING. 결제 정보(Payment)는 호출한 쪽이 같은 트랜잭션에서 만든다
    public void startPayment() {
        if (orderStatus != OrderStatus.READY) {
            throw new ApiException(GeneralResponseCode.PAYMENT_ALREADY_PROCESSED);
        }
        this.orderStatus = OrderStatus.PAYMENT_PENDING;
    }

    // 결제 성공 반영: PAYMENT_PENDING → PAID. paidAt은 결제 승인 시각
    public boolean markPaid(LocalDateTime paidAt) {
        if (orderStatus != OrderStatus.PAYMENT_PENDING) {
            return false;
        }
        this.orderStatus = OrderStatus.PAID;
        this.paidAt = paidAt;
        return true;
    }

    // 결제 실패 반영: PAYMENT_PENDING → PAYMENT_FAILED. 주문 취소(CANCELED)와 구분한다
    public boolean failPayment() {
        if (orderStatus != OrderStatus.PAYMENT_PENDING) {
            return false;
        }
        this.orderStatus = OrderStatus.PAYMENT_FAILED;
        return true;
    }

    // 취소 시작: PAID·READY → CANCEL_REQUESTED
    public void requestCancel() {
        if (!(orderStatus == OrderStatus.PAID || orderStatus == OrderStatus.READY)) {
            throw new ApiException(GeneralResponseCode.ORDER_CANCEL_NOT_ALLOWED);
        }
        this.orderStatus = OrderStatus.CANCEL_REQUESTED;
    }

    // 취소 완료: CANCEL_REQUESTED → CANCELED. 사용자 요청과 보정 스케줄러 중 먼저 반영한 쪽만 바꾼다
    public boolean completeCancel() {
        if (orderStatus != OrderStatus.CANCEL_REQUESTED) {
            return false;
        }
        this.orderStatus = OrderStatus.CANCELED;
        return true;
    }

    // 토스 취소 실패 시 복원: CANCEL_REQUESTED → PAID
    public boolean revertCancel() {
        if (orderStatus != OrderStatus.CANCEL_REQUESTED) {
            return false;
        }
        this.orderStatus = OrderStatus.PAID;
        return true;
    }

    // 관리자 배송 상태 변경: PAID → PREPARING → SHIPPING → DELIVERED (한 단계씩)
    public void advanceDelivery(OrderStatus target) {
        if (target == null || nextDeliveryStatus() != target) {
            throw new ApiException(GeneralResponseCode.ORDER_STATUS_CHANGE_NOT_ALLOWED);
        }
        this.orderStatus = target;
    }

    private OrderStatus nextDeliveryStatus() {
        return switch (orderStatus) {
            case PAID -> OrderStatus.PREPARING;
            case PREPARING -> OrderStatus.SHIPPING;
            case SHIPPING -> OrderStatus.DELIVERED;
            default -> null;
        };
    }
}
