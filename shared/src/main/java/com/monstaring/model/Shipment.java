package com.monstaring.model;

/**
 * Ai đang giao đơn: cửa hàng tự giao hoặc qua hãng vận chuyển. Khách xem được.
 * {@code carrier}: tên người hoặc hãng giao; các trường còn lại có thể null.
 */
public record Shipment(String carrier, String phone, String trackingCode, String trackingUrl) {}
