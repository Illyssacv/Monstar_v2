package com.monstaring.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Phiếu nhập nhiều sản phẩm. Gửi lại cùng {@code requestId} thì không nhập hai lần. */
public record ReceiptRequest(Integer supplierId, List<Line> items, String note, String requestId) {

    /** Mỗi dòng tạo một lô. {@code batchCode} và {@code expiresOn} có thể null. */
    public record Line(Integer productId, Integer quantity, BigDecimal unitCost, LocalDate expiresOn, String batchCode) {}
}
