package com.monstaring.model;

import java.time.OffsetDateTime;

/** Đánh giá của một món trong đơn online. {@code orderCode}, {@code hidden} chỉ gửi cho nhân viên, với khách là null. */
public record Review(Long id, Integer productId, String productName, String authorName, int rating, String comment,
                     OffsetDateTime createdAt, String orderCode, Boolean hidden) {

    public Review forCustomer() { return new Review(id, productId, productName, authorName, rating, comment, createdAt, null, null); }
}
