package com.monstaring.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Đơn khách đặt trên web kèm thông tin giao hàng. {@code finalAmount} đã gồm {@code shippingFee} và trừ {@code discount}
 * (của mã khuyến mãi {@code voucherCode}, null nếu không dùng).
 * {@code trackingToken} chỉ có khi trả về cho khách; {@code items}, {@code history}, {@code updates} null trong danh sách;
 * {@code attention}: việc hãng báo cần nhân viên xử lý, không gửi cho khách;
 * {@code packedAt}: lúc gói xong, null nếu chưa gói, không gửi cho khách;
 * {@code shipment} null khi chưa có thông tin người giao;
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
        String voucherCode,
        BigDecimal discount,
        BigDecimal shippingFee,
        BigDecimal finalAmount,
        OffsetDateTime createdAt,
        OffsetDateTime expiresAt,
        String cancelReason,
        Shipment shipment,
        String attention,
        OffsetDateTime packedAt,
        List<OrderItem> items,
        List<StatusStep> history,
        List<OrderUpdate> updates
) {
    public OnlineOrder withDetails(List<OrderItem> newItems, List<StatusStep> newHistory, List<OrderUpdate> newUpdates) {
        return new OnlineOrder(orderId, trackingToken, code, status, recipientName, phone, address, note,
                paymentMethod, voucherCode, discount, shippingFee, finalAmount, createdAt, expiresAt, cancelReason, shipment, attention, packedAt,
                newItems, newHistory, newUpdates);
    }

    public OnlineOrder withoutToken() {
        return new OnlineOrder(orderId, null, code, status, recipientName, phone, address, note,
                paymentMethod, voucherCode, discount, shippingFee, finalAmount, createdAt, expiresAt, cancelReason, shipment, attention, packedAt,
                items, history, updates);
    }

    public OnlineOrder withExpiresAt(OffsetDateTime time) {
        return new OnlineOrder(orderId, trackingToken, code, status, recipientName, phone, address, note,
                paymentMethod, voucherCode, discount, shippingFee, finalAmount, createdAt, time, cancelReason, shipment, attention, packedAt,
                items, history, updates);
    }

    /** Bỏ những gì chỉ dùng trong cửa hàng. */
    public OnlineOrder forCustomer() {
        return new OnlineOrder(orderId, trackingToken, code, status, recipientName, phone, address, note,
                paymentMethod, voucherCode, discount, shippingFee, finalAmount, createdAt, expiresAt, cancelReason, shipment, null, null,
                items, history, updates);
    }
}
