package com.monstaring.controller;

import com.monstaring.dto.ScanRequest;
import com.monstaring.dto.ScheduleRequest;
import com.monstaring.model.Attendance;
import com.monstaring.model.Role;
import com.monstaring.model.Schedule;
import com.monstaring.model.ShiftType;
import com.monstaring.security.Session;
import com.monstaring.service.AttendanceService;
import com.monstaring.service.ScheduleService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Chấm công + phân ca. */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('ASSISTANT')")
public class StaffOpsController {

    private final AttendanceService attendance;
    private final ScheduleService schedules;

    public StaffOpsController(AttendanceService attendance, ScheduleService schedules) {
        this.attendance = attendance;
        this.schedules = schedules;
    }

    /** Máy chấm công (đăng nhập bằng một tài khoản bất kỳ ở quầy) gửi mã thẻ lên. */
    @PostMapping("/attendance/scan")
    public Map<String, Object> scan(@RequestBody ScanRequest body) throws SQLException {
        return attendance.scan(body.cardCode());
    }

    @GetMapping("/attendance")
    @PreAuthorize("hasRole('MANAGER')")
    public List<Attendance> attendance(@RequestParam(required = false) LocalDate from,
                                       @RequestParam(required = false) LocalDate to,
                                       @RequestParam(required = false) Integer employeeId) throws SQLException {
        if (to == null) to = LocalDate.now();
        if (from == null) from = to.minusDays(6);
        return attendance.list(from, to, employeeId);
    }

    @GetMapping("/shift-types")
    public List<ShiftType> shiftTypes() throws SQLException {
        return schedules.shiftTypes();
    }

    /** Không phải MANAGER thì chỉ xem được lịch của mình. */
    @GetMapping("/schedules")
    public List<Schedule> schedules(@RequestParam(required = false) LocalDate from,
                                    @RequestParam(required = false) LocalDate to,
                                    @RequestParam(required = false) Integer employeeId,
                                    @AuthenticationPrincipal Session session) throws SQLException {
        if (from == null) from = LocalDate.now();
        if (to == null) to = from.plusDays(6);
        if (session.role() != Role.MANAGER) employeeId = session.employeeId();
        return schedules.list(from, to, employeeId);
    }

    @PostMapping("/schedules")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    public Schedule createSchedule(@RequestBody ScheduleRequest body) throws SQLException {
        return schedules.create(body);
    }

    @DeleteMapping("/schedules/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('MANAGER')")
    public void deleteSchedule(@PathVariable int id) throws SQLException {
        schedules.delete(id);
    }
}
