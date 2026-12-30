package com.monstaring.dto;

import java.util.List;

/** Đăng nhập web khách bằng mã. {@code orders}: mã theo dõi các đơn đã đặt trên trình duyệt này, để gắn vào tài khoản. */
public record ShopLoginRequest(String email, String code, List<String> orders) {}
