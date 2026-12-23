package com.monstaring.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Đơn khách đặt trên web kèm thông tin giao hàng. {@code finalAmount} đã gồm {@code shippingFee}.
 * {@code trackingToken} chỉ có khi trả về cho khách; {@code items} và {@code history} null trong danh sách;
 * {@code expiresAt} là lúc đơn chờ sẽ tự hủy, null nếu đơn đã xử lý hoặc không bật tự hủy.
 */
public record OnlineOrder(
        Integer orderId,
        String trackingToken,
        String code,
        String status,
        String recipientName,
        String phone,
        String address,
        String note,
        String paymentMethod,
        BigDecimal shippingFee,
        BigDecimal finalAmount,
        OffsetDateTime createdAt,
        OffsetDateTime expiresAt,
        String cancelReason,
        List<OrderItem> items,
        List<StatusStep> history
) {
    public OnlineOrder withDetails(List<OrderItem> newItems, List<StatusStep> newHistory) {
        return new OnlineOrder(orderId, trackingToken, code, status, recipientName, phone, address, note,
                paymentMethod, shippingFee, finalAmount, createdAt, expiresAt, cancelReason, newItems, newHistory);
    }

    public OnlineOrder withoutToken() {
        return new OnlineOrder(orderId, null, code, status, recipientName, phone, address, note,
                paymentMethod, shippingFee, finalAmount, createdAt, expiresAt, cancelReason, items, history);
    }

    public OnlineOrder withExpiresAt(OffsetDateTime time) {
        return new OnlineOrder(orderId, trackingToken, code, status, recipientName, phone, address, note,
                paymentMethod, shippingFee, finalAmount, createdAt, time, cancelReason, items, history);
    }
}
