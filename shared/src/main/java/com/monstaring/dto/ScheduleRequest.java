package com.monstaring.dto;

import java.time.LocalDate;

/** {@code confirmed}: quản lý đã xem cảnh báo trùng ngày nghỉ và vẫn muốn phân ca; không gửi là chưa. */
public record ScheduleRequest(Integer employeeId, Integer shiftTypeId, LocalDate workDate, Boolean confirmed) {}
