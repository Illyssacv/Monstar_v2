package com.monstaring.model;

import java.time.OffsetDateTime;

/** Một lần điểm của khách thay đổi. {@code balance} là số điểm sau đó. */
public record PointEntry(Integer id, OffsetDateTime at, String orderCode, int change, int balance, String reason) {}
