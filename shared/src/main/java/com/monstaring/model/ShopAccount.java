package com.monstaring.model;

/** Tài khoản khách trên web. Họ tên, số điện thoại, địa chỉ để điền sẵn khi đặt hàng, null khi chưa lưu. */
public record ShopAccount(Long id, String email, String fullName, String phone, String address) {}
