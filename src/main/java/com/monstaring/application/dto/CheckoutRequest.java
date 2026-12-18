package com.monstaring.application.dto;

import java.math.BigDecimal;
import java.util.List;

/** Body của POST /api/orders/checkout (màn hình POS). */
public record CheckoutRequest(
        Integer customerId,          // null = khách lẻ
        List<Line> items,
        BigDecimal discount,
        String paymentMethod,        // CASH | QR | CARD
        String note
) {
    public record Line(Integer productId, Integer quantity) {}
}
