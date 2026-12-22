package com.monstaring.dto;

import java.math.BigDecimal;
import java.util.List;

/** Body của POST /api/orders/checkout (màn hình POS). */
public record CheckoutRequest(
        Integer customerId,          // null = khách lẻ
        List<Line> items,
        BigDecimal discount,
        String paymentMethod,        // CASH | QR | CARD
        String note,
        String requestId             // mã do client sinh cho mỗi lần thanh toán; gửi lại cùng mã thì không bán hai lần
) {
    public record Line(Integer productId, Integer quantity) {}
}
