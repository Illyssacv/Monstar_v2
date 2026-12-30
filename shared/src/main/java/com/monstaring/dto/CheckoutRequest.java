package com.monstaring.dto;

import java.math.BigDecimal;
import java.util.List;

/** Body của POST /api/orders/checkout (màn hình POS). */
public record CheckoutRequest(
        Integer customerId,          // null = khách lẻ
        List<Line> items,
        BigDecimal discount,         // thu ngân tự nhập, chưa gồm mã khuyến mãi và điểm
        String paymentMethod,        // CASH | QR | CARD
        String note,
        String requestId,            // mã do client sinh cho mỗi lần thanh toán; gửi lại cùng mã thì không bán hai lần
        String code,                 // mã hóa đơn đã cấp cùng mã VietQR (POST /api/orders/qr); null = tự sinh
        BigDecimal expectedTotal,    // số tiền đã báo khách; khác tổng tiền hiện tại thì từ chối. null = không kiểm tra
        String voucherCode,          // mã khuyến mãi, null = không dùng
        Integer pointsUsed,          // số điểm khách đổi lấy giảm giá, null = không dùng
        List<Long> appointmentIds,   // các lịch hẹn đã làm xong cần tính tiền, null = không có
        List<ServiceItem> services   // dịch vụ bán thẳng, không qua lịch hẹn, null = không có
) {
    /** Hóa đơn chỉ có sản phẩm. */
    public CheckoutRequest(Integer customerId, List<Line> items, BigDecimal discount, String paymentMethod, String note, String requestId,
                           String code, BigDecimal expectedTotal, String voucherCode, Integer pointsUsed) {
        this(customerId, items, discount, paymentMethod, note, requestId, code, expectedTotal, voucherCode, pointsUsed, null, null);
    }

    /** {@code size}: SMALL dưới 5 kg, MEDIUM 5–15 kg, LARGE trên 15 kg. */
    public record ServiceItem(Integer serviceId, String size, Integer quantity) {}

    public record Line(Integer productId, Integer quantity) {}
}
