package com.monstaring.domain.model;

import java.math.BigDecimal;

/** Bảng products (kèm tên danh mục khi JOIN). */
public record Product(
        Integer id,
        Integer categoryId,
        String categoryName,
        String name,
        String barcode,
        BigDecimal price,
        Integer stockQuantity,
        String unit,
        String description,
        String imageUrl,
        Integer version
) {}
