package com.monstaring.security;

import com.monstaring.http.ApiException;

import java.util.Set;

/** Yêu cầu tối thiểu của mật khẩu mới, dùng chung cho quản lý đặt và nhân viên tự đổi. */
public final class PasswordRules {

    public static final int MIN_LENGTH = 8;
    private static final Set<String> TOO_COMMON = Set.of("12345678", "123456789", "1234567890", "password", "matkhau123", "monstaring");

    private PasswordRules() {}

    public static String check(String password, String username) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw ApiException.badRequest("Mật khẩu tối thiểu " + MIN_LENGTH + " ký tự");
        }
        if (TOO_COMMON.contains(password.toLowerCase()) || password.equalsIgnoreCase(username)
                || password.chars().distinct().count() == 1) {
            throw ApiException.badRequest("Mật khẩu này quá dễ đoán, hãy chọn mật khẩu khác");
        }
        return password;
    }
}
