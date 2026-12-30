package com.monstaring.dto;

import com.monstaring.model.Department;
import com.monstaring.model.Role;

import java.util.List;

/** Thêm / sửa nhân viên. password để trống, departments null khi sửa = giữ nguyên. */
public record EmployeeRequest(
        String fullName,
        String username,
        String password,
        Role role,
        String phone,
        String email,
        String status,
        List<Department> departments
) {}
