package com.monstaring.domain.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Bảng attendance. */
public record Attendance(
        Integer id,
        Integer employeeId,
        String employeeName,
        LocalDate workDate,
        OffsetDateTime checkIn,
        OffsetDateTime checkOut
) {}
