package com.monstaring.service;

import com.monstaring.dao.AttendanceDao;
import com.monstaring.dao.EmployeeDao;
import com.monstaring.dao.LeaveDao;
import com.monstaring.dao.ScheduleDao;
import com.monstaring.db.Database;
import com.monstaring.model.Attendance;
import com.monstaring.model.Employee;
import com.monstaring.model.Leave;
import com.monstaring.model.Schedule;
import com.monstaring.model.Timesheet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** Bảng công tháng, tính lại mỗi lần từ chấm công, lịch ca và đơn nghỉ nên luôn khớp với dữ liệu gốc. */
@Service
public class TimesheetService {

    private final Database db;
    private final EmployeeDao employeeDao;
    private final AttendanceDao attendanceDao;
    private final ScheduleDao scheduleDao;
    private final LeaveDao leaveDao;
    private final int graceMinutes;

    public TimesheetService(Database db, EmployeeDao employeeDao, AttendanceDao attendanceDao, ScheduleDao scheduleDao, LeaveDao leaveDao,
                            @Value("${attendance.grace-minutes}") int graceMinutes) {
        this.db = db;
        this.employeeDao = employeeDao;
        this.attendanceDao = attendanceDao;
        this.scheduleDao = scheduleDao;
        this.leaveDao = leaveDao;
        this.graceMinutes = graceMinutes;
    }

    /** @param employeeId null là mọi nhân viên có mặt trong tháng */
    public List<Timesheet> month(YearMonth month, Integer employeeId) throws SQLException {
        LocalDate from = month.atDay(1), to = month.atEndOfMonth();
        TimesheetRules rules = new TimesheetRules(graceMinutes, LocalDateTime.now());
        return db.run(c -> {
            List<Schedule> schedules = scheduleDao.findByRange(c, from, to, employeeId);
            List<Attendance> attendance = attendanceDao.findByRange(c, from, to, employeeId);
            List<Leave> leaves = leaveDao.findApproved(c, from, to, employeeId);
            List<Timesheet> result = new ArrayList<>();
            for (Employee e : employeeDao.findForMonth(c, from, to, employeeId)) {
                List<Timesheet.Day> days = from.datesUntil(to.plusDays(1)).map(date -> rules.day(date,
                        schedules.stream().filter(s -> s.employeeId().equals(e.id()) && s.workDate().equals(date)).toList(),
                        attendance.stream().filter(a -> a.employeeId().equals(e.id()) && a.workDate().equals(date)).findFirst().orElse(null),
                        leaves.stream().anyMatch(l -> l.employeeId().equals(e.id()) && !date.isBefore(l.startDate()) && !date.isAfter(l.endDate())))).toList();
                result.add(TimesheetRules.total(e.id(), e.fullName(), days));
            }
            return result;
        });
    }

    public byte[] excel(YearMonth month) throws SQLException {
        return TimesheetExcel.write(month, month(month, null));
    }
}
