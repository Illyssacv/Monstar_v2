package com.monstaring.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Bảng attendance. {@code editReason} có khi quản lý đã sửa hoặc ghi tay. */
public record Attendance(
        Integer id,
        Integer employeeId,
        String employeeName,
        LocalDate workDate,
        OffsetDateTime checkIn,
        OffsetDateTime checkOut,
        String editReason
) {}
