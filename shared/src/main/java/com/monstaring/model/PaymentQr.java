package com.monstaring.model;

import java.math.BigDecimal;

/**
 * Mã VietQR cho một hóa đơn. {@code code} là mã hóa đơn và cũng là nội dung chuyển khoản, {@code image} là ảnh PNG
 * (JSON: base64).
 */
public record PaymentQr(String code, BigDecimal amount, String bankName, String accountNumber, String accountName,
                        byte[] image) {}
