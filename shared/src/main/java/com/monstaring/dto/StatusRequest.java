package com.monstaring.dto;

/** Đổi trạng thái đơn. {@code reason}: lý do khi hủy; với đơn online thì khách xem được. */
public record StatusRequest(String status, String reason) {}
