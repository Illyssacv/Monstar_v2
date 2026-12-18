package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;

import java.math.BigDecimal;

/** Hàm kiểm tra dữ liệu đầu vào dùng chung (thay cho @Valid của Spring). */
final class Validate {

    private Validate() {}

    static String required(String value, String field) {
        if (value == null || value.isBlank()) throw BusinessException.badRequest(field + " không được để trống");
        return value.trim();
    }
    static <T> T required(T value, String field) {
        if (value == null) throw BusinessException.badRequest(field + " không được để trống");
        return value;
    }

    static String phone(String value, boolean required) {
        if (value == null || value.isBlank()) {
            if (required) throw BusinessException.badRequest("Số điện thoại không được để trống");
            return null;
        }
        String v = value.trim();
        if (!v.matches("0\\d{9,10}")) throw BusinessException.badRequest("Số điện thoại không hợp lệ (bắt đầu bằng 0, 10–11 số)");
        return v;
    }

    static BigDecimal nonNegative(BigDecimal value, String field) {
        required(value, field);
        if (value.signum() < 0) throw BusinessException.badRequest(field + " không được âm");
        return value;
    }

    static int positive(Integer value, String field) {
        if (value == null || value <= 0) throw BusinessException.badRequest(field + " phải lớn hơn 0");
        return value;
    }

    static String oneOf(String value, String field, String... allowed) {
        required(value, field);
        for (String a : allowed) if (a.equals(value)) return value;
        throw BusinessException.badRequest(field + " chỉ nhận: " + String.join(", ", allowed));
    }

    static String trimToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
