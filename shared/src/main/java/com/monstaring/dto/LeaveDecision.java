package com.monstaring.dto;

/** {@code note} bắt buộc khi từ chối. */
public record LeaveDecision(boolean approved, String note) {}
