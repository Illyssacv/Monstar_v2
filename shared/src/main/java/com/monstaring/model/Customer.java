package com.monstaring.model;

import java.math.BigDecimal;

/** Bảng customers. {@code totalSpent}: tiền hàng đã thực trả; {@code tier}: hạng thành viên tính từ số đó. */
public record Customer(
        Integer id,
        String fullName,
        String phone,
        String email,
        String address,
        Integer loyaltyPoints,
        BigDecimal totalSpent,
        String tier
) {
    /** Hồ sơ gửi lên để thêm hoặc sửa: điểm và hạng do backend tính. */
    public Customer(String fullName, String phone, String email, String address) {
        this(null, fullName, phone, email, address, null, null, null);
    }

    public Customer withTier(String name) {
        return new Customer(id, fullName, phone, email, address, loyaltyPoints, totalSpent, name);
    }
}
