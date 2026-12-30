package com.monstaring.model;

import java.time.OffsetDateTime;
import java.util.List;

/** Hộp thư của người đang đăng nhập. {@code code} null khi không có mã vào ca nào còn dùng được. */
public record Inbox(Code code, List<Message> messages) {

    public record Code(String value, OffsetDateTime expiresAt) {}

    /** {@code link}: đường dẫn màn hình liên quan trên web nhân viên. {@code sender}: người viết, null là thư tự động. */
    public record Message(Long id, String kind, String title, String body, String link, String sender, OffsetDateTime createdAt, boolean read) {}
}
