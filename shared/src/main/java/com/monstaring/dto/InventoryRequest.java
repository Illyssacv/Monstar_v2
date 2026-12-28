package com.monstaring.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Nhập / xuất / điều chỉnh kho một sản phẩm. quantity dương, riêng ADJUST có thể âm; type quyết định cộng hay trừ.
 * {@code batchId}: lô cần xuất hoặc điều chỉnh, null thì tự chọn (xuất lô gần hết hạn trước).
 * {@code unitCost}, {@code expiresOn}: chỉ dùng khi IMPORT, null là không rõ.
 */
public record InventoryRequest(Integer productId, String type, Integer quantity, String note, Integer batchId,
                               BigDecimal unitCost, LocalDate expiresOn) {}
