package com.monstaring.model;

import java.time.OffsetDateTime;

/** Một mốc tiến độ do nhân viên ghi, ví dụ "Đã lấy hàng". Khách xem được. */
public record OrderUpdate(String message, OffsetDateTime at) {}
