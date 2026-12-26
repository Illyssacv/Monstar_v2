package com.monstaring.model;

import java.math.BigDecimal;

/** Sản phẩm hiển thị cho khách. {@code available} đã bị chặn trên nên không lộ tồn kho thật. */
public record ShopProduct(
        Integer id,
        Integer categoryId,
        String categoryName,
        String name,
        BigDecimal price,
        Integer available,
        String unit,
        String description,
        String imageUrl,
        boolean bestSeller
) {}
