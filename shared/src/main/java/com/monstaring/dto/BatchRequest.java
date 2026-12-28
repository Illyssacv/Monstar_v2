package com.monstaring.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Sửa thông tin một lô. Giá nhập mới chỉ áp dụng cho các lần bán sau. */
public record BatchRequest(String code, LocalDate expiresOn, BigDecimal unitCost) {}
