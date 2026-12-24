package com.monstaring.dto;

/** Tự đổi mật khẩu của mình. */
public record PasswordRequest(String currentPassword, String newPassword) {}
