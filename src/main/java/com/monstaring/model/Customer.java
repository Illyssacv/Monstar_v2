package com.monstaring.model;

/** Bảng customers. */
public record Customer(
        Integer id,
        String fullName,
        String phone,
        String email,
        String address,
        Integer loyaltyPoints
) {}
