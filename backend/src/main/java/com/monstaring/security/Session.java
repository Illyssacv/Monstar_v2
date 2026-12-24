package com.monstaring.security;

import com.monstaring.model.Role;

/**
 * Thông tin người đang đăng nhập. Khi {@code mustChangePassword}, phiên không có quyền nào
 * ngoài đổi mật khẩu và đăng xuất (xem {@link TokenFilter}).
 */
public record Session(String token, int employeeId, String username, String fullName, Role role,
                      boolean mustChangePassword) {

    Session withPasswordChanged() { return new Session(token, employeeId, username, fullName, role, false); }
}
