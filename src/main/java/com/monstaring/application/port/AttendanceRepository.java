package com.monstaring.application.port;

import com.monstaring.domain.model.Attendance;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Cổng truy cập dữ liệu; hiện thực: infrastructure.persistence.JdbcAttendanceRepository. */
public interface AttendanceRepository {

    Optional<Attendance> findToday(int employeeId);
    int checkIn(int employeeId);
    void checkOut(int attendanceId);
    Optional<Attendance> findById(int id);
    List<Attendance> findByRange(LocalDate from, LocalDate to, Integer employeeId);
}
