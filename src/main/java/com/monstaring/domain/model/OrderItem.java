package com.monstaring.domain.model;

import java.math.BigDecimal;

/** Bảng order_details. */
public record OrderItem(
        Integer productId,
        String productName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal
) {}
