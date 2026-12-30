package com.monstaring.controller;

import com.monstaring.dto.AttendanceRequest;
import com.monstaring.dto.CodeRequest;
import com.monstaring.dto.CoverRequest;
import com.monstaring.dto.LeaveDecision;
import com.monstaring.dto.LeaveRequest;
import com.monstaring.dto.PunchRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Leave;
import com.monstaring.model.ShiftCover;
import com.monstaring.model.StaffToday;
import com.monstaring.model.Timesheet;
import com.monstaring.service.LeaveService;
import com.monstaring.service.ShiftCoverService;
import com.monstaring.service.TimesheetService;
import com.monstaring.dto.ScheduleRequest;
import com.monstaring.model.Attendance;
import com.monstaring.model.Role;
import com.monstaring.model.Schedule;
import com.monstaring.model.ShiftType;
import com.monstaring.security.Session;
import com.monstaring.service.AttendanceService;
import com.monstaring.service.ScheduleService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/** Chấm công, nghỉ phép, bảng công và phân ca. */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('ASSISTANT')")
public class StaffOpsController {

    private final AttendanceService attendance;
    private final ScheduleService schedules;
    private final LeaveService leaves;
    private final TimesheetService timesheets;
    private final ShiftCoverService covers;

    public StaffOpsController(AttendanceService attendance, ScheduleService schedules, LeaveService leaves, TimesheetService timesheets,
                              ShiftCoverService covers) {
        this.attendance = attendance;
        this.schedules = schedules;
        this.leaves = leaves;
        this.timesheets = timesheets;
        this.covers = covers;
    }

    /** Danh sách để chọn tên ở máy chung, kèm giờ vào, ra hôm nay. Không có email hay số điện thoại đầy đủ. */
    @GetMapping("/attendance/today")
    public List<StaffToday> today() throws SQLException {
        return attendance.today();
    }

    /** Gửi mã vào ca về email đã đăng ký của nhân viên. */
    @PostMapping("/attendance/code")
    public Map<String, Object> sendCode(@RequestBody CodeRequest body) throws SQLException {
        return attendance.sendCode(body.employeeId());
    }

    @PostMapping("/attendance/punch")
    public Attendance punch(@RequestBody PunchRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return attendance.punch(body, session.employeeId());
    }

    /** Sửa giờ, hoặc ghi tay cho ngày chưa có lượt nào. */
    @PutMapping("/attendance")
    @PreAuthorize("hasRole('MANAGER')")
    public Attendance editAttendance(@RequestBody AttendanceRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return attendance.edit(body, session.employeeId());
    }

    /** Bảng công tháng, mặc định tháng này. Không phải MANAGER thì chỉ xem được của mình. */
    @GetMapping("/timesheet")
    public List<Timesheet> timesheet(@RequestParam(required = false) String month, @AuthenticationPrincipal Session session) throws SQLException {
        return timesheets.month(parse(month), session.role() == Role.MANAGER ? null : session.employeeId());
    }

    @GetMapping("/timesheet.xlsx")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<byte[]> timesheetExcel(@RequestParam String month) throws SQLException {
        YearMonth m = parse(month);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header("Content-Disposition", "attachment; filename=\"bang-cong_" + m + ".xlsx\"")
                .body(timesheets.excel(m));
    }

    private static YearMonth parse(String month) {
        if (month == null) return YearMonth.now();
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("'month' phải có dạng yyyy-MM");
        }
    }

    /** Không phải MANAGER thì chỉ xem được đơn của mình. */
    @GetMapping("/leaves")
    public List<Leave> leaves(@AuthenticationPrincipal Session session) throws SQLException {
        return leaves.list(session.role() == Role.MANAGER ? null : session.employeeId());
    }

    @PostMapping("/leaves")
    @ResponseStatus(HttpStatus.CREATED)
    public Leave createLeave(@RequestBody LeaveRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return leaves.create(body, session.employeeId());
    }

    @PostMapping("/leaves/{id}/cancel")
    public Leave cancelLeave(@PathVariable int id, @AuthenticationPrincipal Session session) throws SQLException {
        return leaves.cancel(id, session.employeeId());
    }

    @PostMapping("/leaves/{id}/decision")
    @PreAuthorize("hasRole('MANAGER')")
    public Leave decideLeave(@PathVariable int id, @RequestBody LeaveDecision body, @AuthenticationPrincipal Session session) throws SQLException {
        return leaves.decide(id, body, session.employeeId());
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

    /** Các ca sắp tới bị trống vì người làm được duyệt nghỉ, kèm người có thể thay. */
    @GetMapping("/schedules/uncovered")
    @PreAuthorize("hasRole('MANAGER')")
    public List<ShiftCover> uncoveredShifts() throws SQLException {
        return covers.uncovered();
    }

    @PutMapping("/schedules/{id}/cover")
    @PreAuthorize("hasRole('MANAGER')")
    public Schedule coverShift(@PathVariable int id, @RequestBody CoverRequest body) throws SQLException {
        return covers.assign(id, body.employeeId());
    }

    @DeleteMapping("/schedules/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('MANAGER')")
    public void deleteSchedule(@PathVariable int id) throws SQLException {
        schedules.delete(id);
    }
}
