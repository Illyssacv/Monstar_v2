package com.monstaring.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Bảng products (kèm tên danh mục khi JOIN). {@code price} là giá gốc, {@code salePrice} là giá giảm đã cài (có thể đã hết hạn),
 * {@code sellingPrice} là giá bán lúc này.
 * {@code stockQuantity} gồm cả hàng đã hết hạn chưa xuất bỏ, {@code sellableQuantity} thì không. Từ {@code lowStockAt} trở xuống là sắp hết.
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
        Integer sellableQuantity,
        Integer lowStockAt,
        String unit,
        String description,
        String imageUrl,
        Integer version
) {
    public boolean lowStock() { return sellableQuantity <= lowStockAt; }
}
