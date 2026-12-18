package com.monstaring.domain.model;


import java.time.OffsetDateTime;

/** Bảng employees. passwordHash không bao giờ trả về cho React. */
public record Employee(
        Integer id,
        String fullName,
        String username,
        String passwordHash,
        Role role,
        String phone,
        String email,
        String status,
        OffsetDateTime createdAt
) {}
