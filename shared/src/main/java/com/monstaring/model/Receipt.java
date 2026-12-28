package com.monstaring.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Phiếu nhập hàng, mỗi dòng là một lô. {@code items} null trong danh sách. */
public record Receipt(
        Integer id,
        String code,
        Integer supplierId,
        String supplierName,
        String employeeName,
        BigDecimal totalCost,
        int itemCount,
        String note,
        OffsetDateTime createdAt,
        OffsetDateTime cancelledAt,
        List<Batch> items
) {
    public Receipt withItems(List<Batch> list) {
        return new Receipt(id, code, supplierId, supplierName, employeeName, totalCost, itemCount, note, createdAt, cancelledAt, list);
    }
}
