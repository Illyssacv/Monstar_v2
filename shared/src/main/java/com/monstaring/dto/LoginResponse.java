package com.monstaring.dto;

import com.monstaring.model.Role;

/** {@code mustChangePassword}: phải đổi mật khẩu rồi mới dùng được các chức năng khác. */
public record LoginResponse(String token, int employeeId, String username, String fullName, Role role,
                            boolean mustChangePassword) {}
