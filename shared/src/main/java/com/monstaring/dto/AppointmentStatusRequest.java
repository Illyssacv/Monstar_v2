package com.monstaring.dto;


/** {@code note}: lý do khi hủy, ghi chú kết quả khi làm xong. */
public record AppointmentStatusRequest(String status, String note) {}
