package com.monstaring.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Đơn nghỉ phép. {@code scheduledShifts}: số ca đã phân trong những ngày xin nghỉ. */
public record Leave(
        Integer id,
        Integer employeeId,
        String employeeName,
        LocalDate startDate,
        LocalDate endDate,
        String reason,
        String status,
        String decidedByName,
        String decisionNote,
        int scheduledShifts,
        OffsetDateTime createdAt
) {}
