package com.monstaring.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Đặt hoặc đổi lịch. Dịch vụ theo giờ: {@code date} và {@code time}. Khách sạn: {@code date} là ngày nhận, {@code endDate} là ngày trả.
 * {@code employeeId}, {@code roomId} null thì hệ thống tự chọn người rảnh, phòng trống.
 * {@code confirmed}: người đặt đã đồng ý dù nhân viên nghỉ hoặc ngoài ca (backend trả 428 để hỏi lại).
 */
public record AppointmentRequest(
        Long petId,
        List<Integer> serviceIds,
        LocalDate date,
        LocalTime time,
        LocalDate endDate,
        Integer employeeId,
        Integer roomId,
        String note,
        String requestId,
        Boolean confirmed
) {}
