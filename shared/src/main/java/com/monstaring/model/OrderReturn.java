package com.monstaring.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Một lần khách trả hàng. {@code refundMethod}: CASH hoặc TRANSFER. */
public record OrderReturn(Integer id, OffsetDateTime createdAt, String employeeName, BigDecimal refundAmount,
                          String refundMethod, String reason, List<Item> items) {

    public record Item(Integer productId, String productName, Integer quantity) {}
}
