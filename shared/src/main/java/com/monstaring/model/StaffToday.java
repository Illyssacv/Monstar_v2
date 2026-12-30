package com.monstaring.model;

import java.time.OffsetDateTime;

/** Tình trạng chấm công hôm nay của một nhân viên. {@code contact}: nơi nhận mã đã che bớt, null là chưa đăng ký. */
public record StaffToday(Integer employeeId, String fullName, String contact, OffsetDateTime checkIn, OffsetDateTime checkOut) {}
