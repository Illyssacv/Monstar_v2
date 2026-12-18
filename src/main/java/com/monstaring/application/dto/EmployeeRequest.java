package com.monstaring.application.dto;

import com.monstaring.domain.model.Role;

/** Thêm / sửa nhân viên. password và cardCode để trống khi sửa = giữ nguyên. */
public record EmployeeRequest(
        String fullName,
        String username,
        String password,
        Role role,
        String phone,
        String email,
        String cardCode,
        String status
) {}
