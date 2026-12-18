package com.monstaring.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Bảng orders (hóa đơn) + danh sách chi tiết. */
public record Order(
        Integer id,
        String code,
        Integer customerId,
        String customerName,
        Integer employeeId,
        String employeeName,
        BigDecimal totalAmount,
        BigDecimal discount,
        BigDecimal finalAmount,
        String paymentMethod,
        String status,
        String note,
        OffsetDateTime createdAt,
        List<OrderItem> items
) {
    public Order withItems(List<OrderItem> newItems) {
        return new Order(id, code, customerId, customerName, employeeId, employeeName,
                totalAmount, discount, finalAmount, paymentMethod, status, note, createdAt, newItems);
    }
}
