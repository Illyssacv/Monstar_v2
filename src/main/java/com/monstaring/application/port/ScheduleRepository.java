package com.monstaring.application.port;

import com.monstaring.domain.model.Schedule;
import com.monstaring.domain.model.ShiftType;
import java.time.LocalDate;
import java.util.List;

/** Cổng truy cập dữ liệu; hiện thực: infrastructure.persistence.JdbcScheduleRepository. */
public interface ScheduleRepository {

    List<ShiftType> findShiftTypes();
    List<Schedule> findByRange(LocalDate from, LocalDate to, Integer employeeId);
    int insert(int employeeId, int shiftTypeId, LocalDate workDate);
    boolean delete(int id);
}
