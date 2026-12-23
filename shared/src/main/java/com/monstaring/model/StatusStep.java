package com.monstaring.model;

import java.time.OffsetDateTime;

/** Lúc đơn online chuyển sang một trạng thái. */
public record StatusStep(String status, OffsetDateTime at) {}
