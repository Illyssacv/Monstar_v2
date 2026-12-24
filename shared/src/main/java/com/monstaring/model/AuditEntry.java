package com.monstaring.model;

import java.time.OffsetDateTime;

/** Một dòng nhật ký thao tác. */
public record AuditEntry(OffsetDateTime at, String username, String action, String target, String detail) {}
