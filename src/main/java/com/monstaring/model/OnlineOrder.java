package com.monstaring.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Đơn khách đặt trên web kèm thông tin giao hàng.
 * {@code trackingToken} chỉ có khi trả về cho khách; {@code items} null trong danh sách.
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
        BigDecimal finalAmount,
        OffsetDateTime createdAt,
        List<OrderItem> items
) {
    public OnlineOrder withItems(List<OrderItem> newItems) {
        return new OnlineOrder(orderId, trackingToken, code, status, recipientName, phone, address, note,
                paymentMethod, finalAmount, createdAt, newItems);
    }

    public OnlineOrder withoutToken() {
        return new OnlineOrder(orderId, null, code, status, recipientName, phone, address, note,
                paymentMethod, finalAmount, createdAt, items);
    }
}
