package com.monstaring.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * Sản phẩm hiển thị cho khách. {@code price} là giá bán lúc này, {@code originalPrice} chỉ có khi đang giảm giá.
 * {@code available} đã bị chặn trên nên không lộ tồn kho thật. {@code images}: ảnh tải lên rồi tới link ảnh, ảnh đầu là ảnh chính.
 * {@code rating}: điểm trung bình, null khi chưa có đánh giá.
 */
public record ShopProduct(
        Integer id,
        Integer categoryId,
        String categoryName,
        String name,
        BigDecimal price,
        BigDecimal originalPrice,
        Integer available,
        String unit,
        String description,
        List<String> images,
        boolean bestSeller,
        BigDecimal rating,
        int ratingCount
) {}
