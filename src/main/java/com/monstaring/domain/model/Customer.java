package com.monstaring.domain.model;

/** Bảng customers. */
public record Customer(
        Integer id,
        String fullName,
        String phone,
        String email,
        String address,
        Integer loyaltyPoints
) {}
