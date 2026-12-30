package com.monstaring.dto;

/** Lỗi xảy ra trên trình duyệt. {@code app}: STAFF hoặc SHOP; {@code level}: ERROR hoặc PANIC; {@code page}: đường dẫn trang. */
public record ClientLogRequest(String app, String level, String message, String stack, String page) {}
