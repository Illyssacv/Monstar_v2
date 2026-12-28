package com.monstaring.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Thêm / sửa sản phẩm. salePrice null là không giảm giá, saleEndsOn null là giảm tới khi gỡ. version dùng cho optimistic lock khi sửa. */
public record ProductRequest(
        Integer categoryId,
        String name,
        String barcode,
        BigDecimal price,
        BigDecimal salePrice,
        LocalDate saleEndsOn,
        Integer stockQuantity,
        String unit,
        String description,
        String imageUrl,
        Integer version
) {}
