package com.monstaring.domain.model;

import java.time.LocalDate;
import java.time.LocalTime;

/** Bảng schedules (kèm tên nhân viên + thông tin ca). */
public record Schedule(
        Integer id,
        Integer employeeId,
        String employeeName,
        Integer shiftTypeId,
        String shiftName,
        LocalTime startTime,
        LocalTime endTime,
        LocalDate workDate
) {}
