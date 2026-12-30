package com.monstaring.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Một đơn trong danh sách đơn của tài khoản. {@code updates}: số mốc tiến độ, để web biết đơn có tin mới. */
public record ShopOrderSummary(String trackingToken, String code, String status, int updates, BigDecimal finalAmount, OffsetDateTime createdAt) {}
