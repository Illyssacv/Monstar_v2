package com.monstaring.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Bảng orders (hóa đơn) + danh sách chi tiết. {@code online}: đơn khách đặt trên web.
 * finalAmount = totalAmount − discount + shippingFee.
 */
public record Order(
        Integer id,
        String code,
        Integer customerId,
        String customerName,
        Integer employeeId,
        String employeeName,
        BigDecimal totalAmount,
        BigDecimal discount,
        BigDecimal shippingFee,
        BigDecimal finalAmount,
        String paymentMethod,
        String status,
        String note,
        OffsetDateTime createdAt,
        boolean online,
        List<OrderItem> items
) {
    public Order withItems(List<OrderItem> newItems) {
        return new Order(id, code, customerId, customerName, employeeId, employeeName,
                totalAmount, discount, shippingFee, finalAmount, paymentMethod, status, note, createdAt, online, newItems);
    }
}
