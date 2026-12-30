package com.monstaring.service;

import com.monstaring.http.ApiException;

import java.math.BigDecimal;

/** Hàm kiểm tra dữ liệu đầu vào dùng chung (thay cho @Valid của Spring). */
final class Validate {

    private Validate() {}

    static String required(String value, String field) {
        if (value == null || value.isBlank()) throw ApiException.badRequest(field + " không được để trống");
        return value.trim();
    }
    static <T> T required(T value, String field) {
        if (value == null) throw ApiException.badRequest(field + " không được để trống");
        return value;
    }

    static String maxLength(String value, String field, int max) {
        if (value != null && value.length() > max) throw ApiException.badRequest(field + " tối đa " + max + " ký tự");
        return value;
    }

    static String phone(String value, boolean required) {
        if (value == null || value.isBlank()) {
            if (required) throw ApiException.badRequest("Số điện thoại không được để trống");
            return null;
        }
        String v = value.trim();
        if (!v.matches("0\\d{9,10}")) throw ApiException.badRequest("Số điện thoại không hợp lệ (bắt đầu bằng 0, 10–11 số)");
        return v;
    }

    /** Không bắt buộc. Chỉ nhận một địa chỉ, không có khoảng trắng hay xuống dòng. */
    static String email(String value) {
        String v = maxLength(trimToNull(value), "Email", 100);
        if (v != null && !v.matches("[^\\s@,;<>]+@[^\\s@,;<>]+\\.[^\\s@,;<>]+")) throw ApiException.badRequest("Email không hợp lệ");
        return v;
    }

    static BigDecimal nonNegative(BigDecimal value, String field) {
        required(value, field);
        if (value.signum() < 0) throw ApiException.badRequest(field + " không được âm");
        return value;
    }

    static int positive(Integer value, String field) {
        if (value == null || value <= 0) throw ApiException.badRequest(field + " phải lớn hơn 0");
        return value;
    }

    static String oneOf(String value, String field, String... allowed) {
        required(value, field);
        for (String a : allowed) if (a.equals(value)) return value;
        throw ApiException.badRequest(field + " chỉ nhận: " + String.join(", ", allowed));
    }

    static String trimToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
