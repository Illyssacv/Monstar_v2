package com.monstaring.model;

import java.math.BigDecimal;

/** Bảng order_details. {@code returnedQuantity}: số đã trả lại trong {@code quantity}. */
public record OrderItem(
        Integer productId,
        String productName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal,
        Integer returnedQuantity
) {}
