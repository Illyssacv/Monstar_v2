package com.monstaring.model;

/** Thông tin cửa hàng để in hóa đơn. {@code qrEnabled}: đã cài tài khoản nhận tiền nên tạo được mã VietQR. */
public record ShopInfo(String name, String address, String phone, int receiptWidthMm, boolean qrEnabled) {}
