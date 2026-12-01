package com.commerce.payment.domain;

public enum PaymentType {
    CARD("카드"),
    VIRTUAL_ACCOUNT("가상계좌"),
    EASY_PAY("간편결제"),
    MOBILE_PHONE("휴대폰"),
    TRANSFER("계좌이체"),
    CULTURE_GIFT_CERTIFICATE("문화상품권"),
    BOOK_GIFT_CERTIFICATE("도서문화상품권"),
    GAME_GIFT_CERTIFICATE("게임문화상품권"),
    UNKNOWN("기타");

    private final String text;

    PaymentType(String text) {
        this.text = text;
    }

    public String getText() {
        if (text == null) {
            return UNKNOWN.text;
        }
        return this.text;
    }

    // 화면 표시용. 아직 승인되지 않아 결제 수단이 없으면(null) '기타'
    public static String textOf(PaymentType paymentType) {
        return paymentType == null ? UNKNOWN.getText() : paymentType.getText();
    }
}
