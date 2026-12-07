package com.monstaring.handler;

import com.monstaring.dto.ScanRequest;
import com.monstaring.dto.ScheduleRequest;
import com.monstaring.http.Router;
import com.monstaring.model.Role;
import com.monstaring.service.AttendanceService;
import com.monstaring.service.ScheduleService;

import java.time.LocalDate;

/** Chấm công + phân ca. */
public class StaffOpsHandler {

    private final AttendanceService attendance;
    private final ScheduleService schedules;

    public StaffOpsHandler(AttendanceService attendance, ScheduleService schedules) {
        this.attendance = attendance;
        this.schedules = schedules;
    }

    /**
     * Đăng ký các endpoint chấm công và phân ca:
     * {@code POST /api/attendance/scan}, {@code GET /api/shift-types}, {@code GET /api/schedules} (ASSISTANT+);
     * {@code GET /api/attendance}, {@code POST/DELETE /api/schedules[/{id}]} (MANAGER).
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        // Máy chấm công (đăng nhập bằng một tài khoản bất kỳ ở quầy) gửi mã thẻ lên
        r.post("/api/attendance/scan", Role.ASSISTANT, ctx -> ctx.ok(attendance.scan(ctx.body(ScanRequest.class).cardCode())));
        r.get("/api/attendance", Role.MANAGER, ctx -> {
            LocalDate to = ctx.queryDate("to", LocalDate.now());
            LocalDate from = ctx.queryDate("from", to.minusDays(6));
            ctx.ok(attendance.list(from, to, ctx.queryInt("employeeId")));
        });

        r.get("/api/shift-types", Role.ASSISTANT, ctx -> ctx.ok(schedules.shiftTypes()));
        r.get("/api/schedules", Role.ASSISTANT, ctx -> {
            LocalDate from = ctx.queryDate("from", LocalDate.now());
            LocalDate to = ctx.queryDate("to", from.plusDays(6));
            // Không phải MANAGER thì chỉ xem lịch của mình
            // Lưu ý: không viết "cond ? Integer : int" – Java sẽ unbox Integer null -> NullPointerException
            Integer emp = ctx.session().employeeId();
            if (ctx.session().role() == Role.MANAGER) emp = ctx.queryInt("employeeId");
            ctx.ok(schedules.list(from, to, emp));
        });
        r.post("/api/schedules", Role.MANAGER, ctx -> ctx.created(schedules.create(ctx.body(ScheduleRequest.class))));
        r.delete("/api/schedules/{id}", Role.MANAGER, ctx -> {
            schedules.delete(ctx.pathInt("id"));
            ctx.noContent();
        });
    }
}
