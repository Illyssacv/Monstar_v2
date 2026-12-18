package com.monstaring.domain.model;

import java.time.OffsetDateTime;

/** Bảng inventory_transactions (lịch sử nhập/xuất kho). */
public record InventoryTransaction(
        Integer id,
        Integer productId,
        String productName,
        Integer employeeId,
        String employeeName,
        String type,
        Integer quantity,
        String note,
        OffsetDateTime createdAt
) {}
