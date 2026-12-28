package com.monstaring.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Một lô hàng trong kho. {@code expiresOn}: ngày cuối còn dùng được, null là không có hạn hoặc không rõ.
 * {@code unitCost}: giá nhập, null là không rõ hoặc người xem không phải quản lý. {@code quantity} là số lượng lúc nhập.
 */
public record Batch(
        Integer id,
        Integer productId,
        String productName,
        String unit,
        String code,
        LocalDate expiresOn,
        BigDecimal unitCost,
        Integer quantity,
        Integer remaining,
        String receiptCode,
        String supplierName,
        OffsetDateTime createdAt
) {
    public Batch withoutCost() {
        return new Batch(id, productId, productName, unit, code, expiresOn, null, quantity, remaining, receiptCode, supplierName, createdAt);
    }
}
