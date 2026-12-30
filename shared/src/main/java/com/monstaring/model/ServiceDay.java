package com.monstaring.model;

import java.time.LocalTime;
import java.util.List;

/** Lịch dịch vụ của một ngày, mỗi người chăm sóc một cột. {@code opens}, {@code closes}: giờ nhận khách. */
public record ServiceDay(LocalTime opens, LocalTime closes, List<Groomer> groomers, List<Appointment> appointments) {

    /** {@code hours}: các khoảng giờ có ca làm, trống là không làm ngày này. */
    public record Groomer(Integer employeeId, String fullName, boolean onLeave, List<Hours> hours) {}

    public record Hours(LocalTime from, LocalTime to) {}
}
