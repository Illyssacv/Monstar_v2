package com.monstaring.model;

import java.time.OffsetDateTime;

/** Tình trạng chấm công hôm nay của một nhân viên. {@code contact}: email nhận thêm mã (đã che bớt), null là chỉ gửi vào hộp thư. */
public record StaffToday(Integer employeeId, String fullName, String contact, OffsetDateTime checkIn, OffsetDateTime checkOut) {}
