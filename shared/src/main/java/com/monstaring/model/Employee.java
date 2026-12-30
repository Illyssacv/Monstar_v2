package com.monstaring.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.OffsetDateTime;
import java.util.List;

/** Bảng employees. passwordHash không bao giờ trả về cho React. */
public record Employee(
        Integer id,
        String fullName,
        String username,
        @JsonIgnore String passwordHash,
        Role role,
        List<Department> departments,
        String phone,
        String email,
        String status,
        boolean mustChangePassword,
        OffsetDateTime createdAt
) {}
