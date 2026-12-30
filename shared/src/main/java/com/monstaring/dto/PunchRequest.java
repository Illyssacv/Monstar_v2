package com.monstaring.dto;

/** Vào ca hoặc ra ca. {@code action}: CHECK_IN hoặc CHECK_OUT; {@code code}: mã 6 số, null khi tự ra ca bằng tài khoản của mình. */
public record PunchRequest(Integer employeeId, String action, String code) {}
