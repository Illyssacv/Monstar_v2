package com.monstaring.security;

import com.monstaring.model.Role;

/** Thông tin người đang đăng nhập (tương tự UserSession trong bản Swing). */
public record Session(String token, int employeeId, String username, String fullName, Role role) {}
