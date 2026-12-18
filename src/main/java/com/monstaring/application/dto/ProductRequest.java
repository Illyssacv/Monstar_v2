package com.monstaring.application.dto;

import java.math.BigDecimal;

/** Thêm / sửa sản phẩm. version dùng cho optimistic lock khi sửa. */
public record ProductRequest(
        Integer categoryId,
        String name,
        String barcode,
        BigDecimal price,
        Integer stockQuantity,
        String unit,
        String description,
        String imageUrl,
        Integer version
) {}
