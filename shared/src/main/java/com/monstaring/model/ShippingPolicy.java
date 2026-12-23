package com.monstaring.model;

import java.math.BigDecimal;

/** Phí giao hàng đồng giá. {@code freeFrom}: tiền hàng từ mức này thì miễn phí, null là không miễn. */
public record ShippingPolicy(BigDecimal fee, BigDecimal freeFrom) {

    public BigDecimal feeFor(BigDecimal goodsTotal) {
        return freeFrom != null && goodsTotal.compareTo(freeFrom) >= 0 ? BigDecimal.ZERO : fee;
    }
}
