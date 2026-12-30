package com.monstaring.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Bảng công một tháng của một nhân viên. Mọi thời lượng tính bằng phút. */
public record Timesheet(
        Integer employeeId,
        String employeeName,
        int workDays,
        int workedMinutes,
        int outsideMinutes,
        int lateCount,
        int lateMinutes,
        int earlyCount,
        int earlyMinutes,
        int missingCheckOuts,
        int absentShifts,
        int leaveDays,
        List<Day> days
) {
    /**
     * {@code workedMinutes}: phần giờ làm nằm trong ca đã phân; {@code outsideMinutes}: giờ làm của ngày không có lịch.
     * Ngày thiếu giờ ra thì cả hai đều là 0 cho tới khi quản lý sửa.
     */
    public record Day(
            LocalDate date,
            List<String> shifts,
            OffsetDateTime checkIn,
            OffsetDateTime checkOut,
            int workedMinutes,
            int outsideMinutes,
            int lateMinutes,
            int earlyMinutes,
            boolean missingCheckOut,
            int absentShifts,
            boolean onLeave,
            String editReason
    ) {}
}
