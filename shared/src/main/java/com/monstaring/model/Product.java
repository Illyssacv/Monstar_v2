package com.monstaring.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Bảng products (kèm tên danh mục khi JOIN). {@code price} là giá gốc, {@code salePrice} là giá giảm đã cài (có thể đã hết hạn),
 * {@code sellingPrice} là giá bán lúc này.
 */
public record Product(
        Integer id,
        Integer categoryId,
        String categoryName,
        String name,
        String barcode,
        BigDecimal price,
        BigDecimal salePrice,
        LocalDate saleEndsOn,
        BigDecimal sellingPrice,
        Integer stockQuantity,
        String unit,
        String description,
        String imageUrl,
        Integer version
) {}
