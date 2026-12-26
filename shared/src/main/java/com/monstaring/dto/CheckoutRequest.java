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
        String requestId,            // mã do client sinh cho mỗi lần thanh toán; gửi lại cùng mã thì không bán hai lần
        String code,                 // mã hóa đơn đã cấp cùng mã VietQR (POST /api/orders/qr); null = tự sinh
        BigDecimal expectedTotal     // số tiền khách vừa chuyển; khác tổng tiền hiện tại thì từ chối. null = không kiểm tra
) {
    public record Line(Integer productId, Integer quantity) {}
}
