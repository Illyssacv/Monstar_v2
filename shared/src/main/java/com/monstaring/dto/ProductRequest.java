package com.monstaring.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Thêm / sửa sản phẩm. salePrice null là không giảm giá, saleEndsOn null là giảm tới khi gỡ.
 * lowStockAt null là giữ mức cũ (10 khi thêm mới). version dùng cho optimistic lock khi sửa.
 */
public record ProductRequest(
        Integer categoryId,
        String name,
        String barcode,
        BigDecimal price,
        BigDecimal salePrice,
        LocalDate saleEndsOn,
        Integer stockQuantity,
        Integer lowStockAt,
        String unit,
        String description,
        String imageUrl,
        Integer version
) {}
