package com.monstaring.dto;

import java.time.LocalDate;
import java.time.LocalTime;

/** Quản lý sửa hoặc ghi tay giờ công của một nhân viên trong một ngày. {@code checkOut} null là chưa ra ca. */
public record AttendanceRequest(Integer employeeId, LocalDate workDate, LocalTime checkIn, LocalTime checkOut, String reason) {}
