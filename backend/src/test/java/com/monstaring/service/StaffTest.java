package com.monstaring.service;

import com.monstaring.dao.AuditDao;
import com.monstaring.dto.AttendanceRequest;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.EmployeeRequest;
import com.monstaring.dto.LeaveDecision;
import com.monstaring.dto.LeaveRequest;
import com.monstaring.dto.NoticeRequest;
import com.monstaring.dto.PunchRequest;
import com.monstaring.dto.ScheduleRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Department;
import com.monstaring.model.Employee;
import com.monstaring.model.Inbox;
import com.monstaring.model.Leave;
import com.monstaring.model.Role;
import com.monstaring.model.Timesheet;
import com.monstaring.notify.CodeSender;
import com.monstaring.security.RateLimiter;
import com.monstaring.security.Session;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

/** Mã vào ca, sửa chấm công, nghỉ phép và bảng công. Nhân viên mẫu: 2 quản lý, 3 thu ngân, 4 phụ việc. */
@Import(StaffTest.FakeEmail.class)
@TestPropertySource(properties = {"rate-limit.attendance-code=1000/60", "attendance.grace-minutes=5"})
class StaffTest extends DatabaseTest {

    private static final int MANAGER = 2, CASHIER = 3, ASSISTANT = 4;
    /** Tháng trước, để mọi ngày đều đã qua. */
    private static final YearMonth MONTH = YearMonth.now().minusMonths(1);
    private static final LocalDate DAY = MONTH.atDay(10);
    private static final int MORNING = 1, AFTERNOON = 2;       // 07:30–12:00, 13:00–17:30

    static class FakeSender implements CodeSender {
        String lastCode;
        boolean broken, configured = true;

        @Override public boolean configured() { return configured; }
        @Override public String contactOf(Employee e) { return e.email(); }
        @Override public void send(Employee e, String code, int minutes) throws Exception {
            if (broken) throw new java.io.IOException("máy chủ email không trả lời");
            lastCode = code;
        }
    }

    @TestConfiguration
    static class FakeEmail {
        @Bean @Primary FakeSender fakeSender() { return new FakeSender(); }
    }

    @Autowired AttendanceService attendance;
    @Autowired LeaveService leaves;
    @Autowired ScheduleService schedules;
    @Autowired TimesheetService timesheets;
    @Autowired InboxService inbox;
    @Autowired EmployeeService employees;
    @Autowired ShopService shop;
    @Autowired OrderService orders;
    @Autowired DailyReport report;
    @Autowired FakeSender email;
    @Autowired AuditDao audit;

    @BeforeEach
    void clean() throws Exception {
        execute("DELETE FROM attendance");
        execute("DELETE FROM schedules");
        execute("DELETE FROM employee_leaves");
        execute("DELETE FROM inbox_messages");
        email.broken = false;
        email.configured = true;
        email.lastCode = null;
    }

    // ---------- Vào ca, ra ca ----------

    @Test
    void codeOpensTheShiftOnceAndOwnerLeavesWithoutCode() throws Exception {
        assertEquals("cashier01@monstaring.vn", attendance.sendCode(CASHIER).get("email"));
        String code = email.lastCode;
        assertTrue(code.matches("\\d{6}"));
        assertThrows(ApiException.class, () -> in(CASHIER, wrong(code)));
        assertNotNull(in(CASHIER, code).checkIn());
        assertEquals(409, assertThrows(ApiException.class, () -> in(CASHIER, code)).getStatus(), "bấm đúp không thành ra ca");
        assertNull(attendance.today().stream().filter(s -> s.employeeId() == CASHIER).findFirst().orElseThrow().checkOut());

        assertThrows(ApiException.class, () -> out(CASHIER, null, ASSISTANT), "người khác bấm hộ phải có mã");
        assertNotNull(out(CASHIER, null, CASHIER).checkOut());
        assertThrows(ApiException.class, () -> out(CASHIER, null, CASHIER));
    }

    @Test
    void codeOfOneEmployeeDoesNotWorkForAnother() throws Exception {
        attendance.sendCode(CASHIER);
        String code = email.lastCode;
        attendance.sendCode(ASSISTANT);
        if (code.equals(email.lastCode)) return;       // một phần triệu
        assertThrows(ApiException.class, () -> in(ASSISTANT, code));
        assertEquals(0, count("attendance"));
    }

    @Test
    void sameCodeUsedAtOnceOpensOneShift() throws Exception {
        attendance.sendCode(CASHIER);
        String code = email.lastCode;
        List<Callable<Object>> work = new ArrayList<>();
        for (int i = 0; i < 8; i++) work.add(() -> in(CASHIER, code));
        int ok = 0;
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var f : pool.invokeAll(work)) {
                try { f.get(); ok++; } catch (java.util.concurrent.ExecutionException e) { assertInstanceOf(ApiException.class, e.getCause()); }
            }
        }
        assertEquals(1, ok);
        assertEquals(1, count("attendance"));
    }

    @Test
    void codeExpiresLocksAndIsLimited() {
        long[] now = {0};
        PunchCodes codes = new PunchCodes(new RateLimiter(3, Duration.ofHours(1)), () -> now[0]);
        String code = codes.create(1);
        now[0] = Duration.ofMinutes(5).toNanos();
        assertThrows(ApiException.class, () -> codes.use(1, code), "quá 5 phút");

        String second = codes.create(1);
        for (int i = 0; i < 5; i++) assertThrows(ApiException.class, () -> codes.use(1, wrong(second)));
        assertThrows(ApiException.class, () -> codes.use(1, second), "sai 5 lần thì mã đúng cũng bị hủy");

        String third = codes.create(1);
        assertEquals(429, assertThrows(ApiException.class, () -> codes.create(1)).getStatus());
        codes.use(1, " " + third.substring(0, 3) + " " + third.substring(3));
        assertThrows(ApiException.class, () -> codes.use(1, third), "dùng một lần");
    }

    @Test
    void codeIsInTheInboxEvenWithoutEmail() throws Exception {
        email.configured = false;
        assertNull(attendance.sendCode(CASHIER).get("email"));
        assertNull(email.lastCode);
        assertNull(inboxOf(ASSISTANT, Role.ASSISTANT).code(), "người khác không thấy mã");
        assertNull(inboxOf(MANAGER, Role.MANAGER).code(), "quản lý cũng không");
        in(CASHIER, inboxOf(CASHIER, Role.CASHIER).code().value());
        assertNull(inboxOf(CASHIER, Role.CASHIER).code(), "dùng rồi thì mã biến mất");

        email.configured = true;
        email.broken = true;
        var sent = attendance.sendCode(ASSISTANT);
        assertEquals(true, sent.get("emailFailed"));
        assertNull(sent.get("email"));
        in(ASSISTANT, inboxOf(ASSISTANT, Role.ASSISTANT).code().value());
    }

    // ---------- Hộp thư ----------

    @Test
    void activityReachesTheRightPeople() throws Exception {
        LocalDate day = LocalDate.now().plusDays(3);
        Leave l = leaves.create(new LeaveRequest(day, day, "Việc nhà"), CASHIER);
        assertEquals(List.of("LEAVE"), kinds(MANAGER, Role.MANAGER));
        assertEquals(List.of(), kinds(CASHIER, Role.CASHIER));
        leaves.decide(l.id(), new LeaveDecision(false, "Thiếu người"), MANAGER);
        var s = schedules.create(new ScheduleRequest(CASHIER, MORNING, day, false));
        schedules.delete(s.id());
        edit(CASHIER, DAY, "07:30", "12:00", "quên");
        assertEquals(List.of("ATTENDANCE", "SCHEDULE", "SCHEDULE", "LEAVE"), kinds(CASHIER, Role.CASHIER));
        assertEquals(List.of(), kinds(ASSISTANT, Role.ASSISTANT));
        assertEquals(1, kinds(MANAGER, Role.MANAGER).size());
    }

    @Test
    void failedWorkSendsNothing() throws Exception {
        LocalDate day = LocalDate.now().plusDays(3);
        schedules.create(new ScheduleRequest(CASHIER, MORNING, day, false));
        assertThrows(Exception.class, () -> schedules.create(new ScheduleRequest(CASHIER, MORNING, day, false)));
        assertEquals(1, count("inbox_messages"));
    }

    @Test
    void readingOnlyTouchesOwnMessages() throws Exception {
        LocalDate day = LocalDate.now().plusDays(3);
        schedules.create(new ScheduleRequest(CASHIER, MORNING, day, false));
        long id = inboxOf(CASHIER, Role.CASHIER).messages().getFirst().id();
        inbox.markRead(ASSISTANT, id);
        inbox.markAllRead(ASSISTANT, id);
        assertFalse(inboxOf(CASHIER, Role.CASHIER).messages().getFirst().read());
        inbox.markAllRead(CASHIER, id - 1);
        assertFalse(inboxOf(CASHIER, Role.CASHIER).messages().getFirst().read(), "thư tới sau lúc bấm vẫn chưa đọc");
        inbox.markAllRead(CASHIER, id);
        assertTrue(inboxOf(CASHIER, Role.CASHIER).messages().getFirst().read());
    }

    @Test
    void dailyReportGoesToManagersOnce() throws Exception {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        shift(yesterday, MORNING);
        assertEquals(1, report.send(yesterday));
        assertEquals(0, report.send(yesterday), "chạy lại không gửi trùng");
        var m = inboxOf(MANAGER, Role.MANAGER).messages().getFirst();
        assertEquals("REPORT", m.kind());
        assertTrue(m.body().contains("Doanh thu ") && m.body().contains("1 ca vắng"), m.body());
        assertEquals(List.of(), kinds(CASHIER, Role.CASHIER));
        assertEquals(List.of(), kinds(MANAGER, Role.CASHIER), "bị hạ quyền thì không đọc được báo cáo cũ");
    }

    @Test
    void managerNoticeReachesChosenPeopleOnce() throws Exception {
        assertEquals(2, inbox.sendNotice(new NoticeRequest("Họp cửa hàng", "18h tối nay", null, "r1"), MANAGER));
        assertEquals(2, inbox.sendNotice(new NoticeRequest("Họp cửa hàng", "18h tối nay", null, "r1"), MANAGER), "gửi lại không nhân đôi");
        assertEquals(List.of(), kinds(MANAGER, Role.MANAGER), "người gửi không tự nhận");
        var m = inboxOf(ASSISTANT, Role.ASSISTANT).messages();
        assertEquals(1, m.size());
        assertNotNull(m.getFirst().sender());

        assertEquals(1, inbox.sendNotice(new NoticeRequest("Riêng", null, List.of(CASHIER), "r2"), MANAGER));
        assertEquals(2, kinds(CASHIER, Role.CASHIER).size());
        assertEquals(1, kinds(ASSISTANT, Role.ASSISTANT).size());
        for (var bad : List.of(new NoticeRequest(" ", "x", null, "r3"), new NoticeRequest("x", null, List.of(), "r4"),
                new NoticeRequest("x", null, List.of(MANAGER), "r5"), new NoticeRequest("x", null, null, null), new NoticeRequest("x", "y".repeat(1001), null, "r6"))) {
            assertEquals(400, assertThrows(ApiException.class, () -> inbox.sendNotice(bad, MANAGER)).getStatus());
        }
        assertEquals(3, count("inbox_messages"));
        assertEquals(2, db.run(c -> audit.search(c, LocalDate.now(), LocalDate.now(), "Gửi thông báo")).size());
    }

    @Test
    void noticeSentTwiceAtOnceArrivesOnce() throws Exception {
        var r = new NoticeRequest("Đồng thời", null, null, "same");
        List<Callable<Integer>> work = new ArrayList<>();
        for (int i = 0; i < 6; i++) work.add(() -> inbox.sendNotice(r, MANAGER));
        try (var pool = Executors.newFixedThreadPool(6)) {
            for (var f : pool.invokeAll(work)) assertEquals(2, f.get());
        }
        assertEquals(2, count("inbox_messages"));
    }

    // ---------- Bộ phận ----------

    @Test
    void confirmedOrderGoesToPackingWithoutCustomerData() throws Exception {
        var placed = shop.placeOrder(new ShopOrderRequest("Khách Bí Mật", "0977123456", "1 Phố Vắng", null, "CASH", null,
                List.of(new CheckoutRequest.Line(PRODUCT, 2)), null, null), null);
        assertEquals(List.of(), kinds(ASSISTANT, Role.ASSISTANT), "chưa xác nhận thì chưa đóng gói");
        orders.changeStatus(placed.orderId(), "CONFIRMED", null, CASHIER);
        var m = inboxOf(ASSISTANT, Role.ASSISTANT).messages().getFirst();
        assertEquals("PACKING", m.kind());
        assertTrue(m.body().startsWith("2 × ") && !m.body().contains("null"), m.body());
        assertFalse((m.title() + m.body()).contains("Bí Mật") || m.body().contains("0977123456"));
        orders.changeStatus(placed.orderId(), "CANCELLED", null, CASHIER);
        assertTrue(inboxOf(ASSISTANT, Role.ASSISTANT).messages().getFirst().title().contains("ngừng đóng gói"));
        assertFalse(kinds(CASHIER, Role.CASHIER).contains("PACKING"));
    }

    @Test
    void stockListGoesToStockDepartmentOnce() throws Exception {
        assertEquals(0, report.sendStockList(LocalDate.now()), "không có gì cần xem thì không gửi");
        int before = number("SELECT low_stock_at FROM products WHERE id = 1");
        execute("UPDATE products SET low_stock_at = 1000 WHERE id = 1");
        try {
            assertEquals(1, report.sendStockList(LocalDate.now()));
            assertEquals(0, report.sendStockList(LocalDate.now()));
            assertTrue(inboxOf(ASSISTANT, Role.ASSISTANT).messages().getFirst().body().contains("Sắp hết: "));
        } finally {
            execute("UPDATE products SET low_stock_at = " + before + " WHERE id = 1");
        }
    }

    @Test
    void departmentsAreSavedKeptAndLogged() throws Exception {
        var manager = new Session("t", MANAGER, "manager01", "QL", Role.MANAGER, false);
        Employee e = employees.get(CASHIER);
        var edited = employees.update(CASHIER, request(e, List.of(Department.STOCK, Department.SALES, Department.STOCK)), manager);
        assertEquals(List.of(Department.SALES, Department.STOCK), edited.departments());
        assertEquals(edited.departments(), employees.update(CASHIER, request(e, null), manager).departments(), "app cũ không gửi thì giữ nguyên");
        assertEquals(List.of(), employees.update(CASHIER, request(e, List.of()), manager).departments());
        assertTrue(db.run(c -> audit.search(c, LocalDate.now(), LocalDate.now(), "bộ phận")).getFirst().detail().contains("Bán hàng, Kiểm kho → chưa có"));
        assertThrows(Exception.class, () -> execute("UPDATE employees SET departments = '{BOSS}' WHERE id = 3"));
        employees.update(CASHIER, request(e, e.departments()), manager);
    }

    private static EmployeeRequest request(Employee e, List<Department> departments) {
        return new EmployeeRequest(e.fullName(), e.username(), null, e.role(), e.phone(), e.email(), e.status(), departments);
    }

    @Test
    void oldMessagesAreCleaned() throws Exception {
        LocalDate day = LocalDate.now().plusDays(3);
        schedules.create(new ScheduleRequest(CASHIER, MORNING, day, false));
        schedules.create(new ScheduleRequest(CASHIER, AFTERNOON, day, false));
        execute("UPDATE inbox_messages SET created_at = now() - interval '91 days' WHERE id = (SELECT min(id) FROM inbox_messages)");
        assertEquals(1, inbox.deleteOld());
        assertEquals(1, count("inbox_messages"));
    }

    // ---------- Quản lý sửa ----------

    @Test
    void managerEditsNeedAReasonAndAreLogged() throws Exception {
        assertThrows(ApiException.class, () -> edit(CASHIER, DAY, "07:30", "12:00", " "));
        assertThrows(ApiException.class, () -> edit(CASHIER, DAY, "12:00", "07:30", "x"));
        assertThrows(ApiException.class, () -> edit(CASHIER, LocalDate.now().plusDays(1), "07:30", null, "x"));
        edit(CASHIER, DAY, "07:30", null, "quên quẹt");
        assertEquals("chốt với quản lý", edit(CASHIER, DAY, "07:45", "12:00", "chốt với quản lý").editReason());
        assertEquals(1, count("attendance"));
        var entry = db.run(c -> audit.search(c, LocalDate.now(), LocalDate.now(), null)).getFirst();
        assertEquals("Sửa chấm công", entry.action());
        assertTrue(entry.detail().contains("07:30–? → 07:45–12:00 – chốt với quản lý"), entry.detail());
    }

    // ---------- Nghỉ phép ----------

    @Test
    void leaveGoesThroughApproval() throws Exception {
        LocalDate from = LocalDate.now().plusDays(3);
        Leave l = leaves.create(new LeaveRequest(from, from.plusDays(1), "Việc nhà"), CASHIER);
        assertEquals("PENDING", l.status());
        assertThrows(ApiException.class, () -> leaves.create(new LeaveRequest(from.plusDays(1), from.plusDays(5), "Trùng"), CASHIER));
        assertNotNull(leaves.create(new LeaveRequest(from, from, "Người khác"), ASSISTANT));
        assertEquals(404, assertThrows(ApiException.class, () -> leaves.cancel(l.id(), ASSISTANT)).getStatus(), "không rút được đơn của người khác");

        assertThrows(ApiException.class, () -> leaves.decide(l.id(), new LeaveDecision(false, null), MANAGER), "từ chối phải có lý do");
        assertEquals("APPROVED", leaves.decide(l.id(), new LeaveDecision(true, null), MANAGER).status());
        assertThrows(ApiException.class, () -> leaves.decide(l.id(), new LeaveDecision(true, null), MANAGER));
        assertThrows(ApiException.class, () -> leaves.cancel(l.id(), CASHIER), "đã duyệt thì không tự rút");

        assertEquals("REJECTED", leaves.decide(l.id(), new LeaveDecision(false, "Đổi lịch"), MANAGER).status());
        assertNotNull(leaves.create(new LeaveRequest(from, from, "Gửi lại"), CASHIER));
    }

    @Test
    void employeesOnlySeeTheirOwn() throws Exception {
        LocalDate day = LocalDate.now().plusDays(3);
        leaves.create(new LeaveRequest(day, day, "A"), CASHIER);
        leaves.create(new LeaveRequest(day, day, "B"), ASSISTANT);
        assertEquals(List.of("A"), leaves.list(CASHIER).stream().map(Leave::reason).toList());
        assertEquals(2, leaves.list(null).size());
        assertEquals(List.of(CASHIER), timesheets.month(MONTH, CASHIER).stream().map(Timesheet::employeeId).toList());
        assertEquals(3, timesheets.month(MONTH, null).size());
    }

    @Test
    void schedulingOnApprovedLeaveNeedsConfirmation() throws Exception {
        LocalDate day = LocalDate.now().plusDays(3);
        Leave l = leaves.create(new LeaveRequest(day, day, "Khám bệnh"), CASHIER);
        schedules.create(new ScheduleRequest(CASHIER, MORNING, day, false));       // chưa duyệt thì chưa cảnh báo
        assertEquals(1, leaves.list(CASHIER).getFirst().scheduledShifts());
        leaves.decide(l.id(), new LeaveDecision(true, null), MANAGER);
        assertEquals(428, assertThrows(ApiException.class, () -> schedules.create(new ScheduleRequest(CASHIER, AFTERNOON, day, false))).getStatus());
        assertNotNull(schedules.create(new ScheduleRequest(CASHIER, AFTERNOON, day, true)));
        assertNotNull(schedules.create(new ScheduleRequest(ASSISTANT, AFTERNOON, day, false)));
    }

    // ---------- Bảng công ----------

    @Test
    void onlyTimeInsideShiftsCounts() throws Exception {
        shift(DAY, MORNING, AFTERNOON);
        edit(CASHIER, DAY, "07:00", "18:00", "x");
        assertDay(540, 0, 0, 0, 0, day(DAY));       // hai ca 4,5 giờ, không tính đến sớm, ở lại và nghỉ trưa
        edit(CASHIER, DAY, "07:35", "17:25", "x");
        assertDay(530, 0, 0, 0, 0, day(DAY));       // trễ, về sớm đúng 5 phút thì bỏ qua
        edit(CASHIER, DAY, "07:36", "17:20", "x");
        assertDay(524, 0, 6, 10, 0, day(DAY));
    }

    @Test
    void missedShiftIsAbsentNotLate() throws Exception {
        shift(DAY, MORNING, AFTERNOON);
        edit(CASHIER, DAY, "13:10", "17:30", "x");
        assertDay(260, 0, 10, 0, 1, day(DAY));
        execute("DELETE FROM attendance");
        assertDay(0, 0, 0, 0, 2, day(DAY));
        execute("INSERT INTO employee_leaves (employee_id, start_date, end_date, status) VALUES (3, '" + DAY.minusDays(1) + "', '" + DAY + "', 'APPROVED')");
        assertDay(0, 0, 0, 0, 0, day(DAY));
        assertEquals(2, sheet().leaveDays());
    }

    @Test
    void forgottenCheckOutAndUnscheduledWorkStandOut() throws Exception {
        shift(DAY, MORNING);
        edit(CASHIER, DAY, "07:40", null, "x");
        assertTrue(day(DAY).missingCheckOut());
        assertDay(0, 0, 10, 0, 0, day(DAY));
        edit(CASHIER, DAY.plusDays(1), "08:00", "10:30", "x");      // không có lịch
        assertDay(0, 150, 0, 0, 0, day(DAY.plusDays(1)));
        assertEquals(1, sheet().missingCheckOuts());
        assertEquals(0, sheet().workDays());
    }

    @Test
    void monthMatchesAttendance() throws Exception {
        int minutes = 0;
        for (int i = 1; i <= 20; i++) {
            shift(MONTH.atDay(i), MORNING);
            edit(CASHIER, MONTH.atDay(i), "08:%02d".formatted(i), "12:00", "x");
            minutes += 240 - i;
        }
        Timesheet t = sheet();
        assertEquals(20, t.workDays());
        assertEquals(minutes, t.workedMinutes());
        assertEquals(20, t.lateCount());
        assertEquals(20 * 30 + 210, t.lateMinutes());
        assertEquals(t.workedMinutes(), t.days().stream().mapToInt(Timesheet.Day::workedMinutes).sum());
        assertEquals(20, number("SELECT count(*) FROM attendance WHERE work_date BETWEEN '" + MONTH.atDay(1) + "' AND '" + MONTH.atEndOfMonth() + "'"));
        assertTrue(timesheets.excel(MONTH).length > 2000);
    }

    @Test
    void todaysUnfinishedShiftIsNotAbsent() throws Exception {
        LocalDate today = LocalDate.now();
        var now = today.atTime(9, 0);
        var rules = new TimesheetRules(5, now);
        schedules.create(new ScheduleRequest(CASHIER, MORNING, today, false));
        var shifts = schedules.list(today, today, CASHIER);
        assertEquals(0, rules.day(today, shifts, null, false).absentShifts());
        assertEquals(1, new TimesheetRules(5, today.atTime(12, 0)).day(today, shifts, null, false).absentShifts());
    }

    // ---------- Helper ----------

    private Object call(int employee, String action, String code, int by) throws Exception { return attendance.punch(new PunchRequest(employee, action, code), by); }

    private com.monstaring.model.Attendance in(int employee, String code) throws Exception { return (com.monstaring.model.Attendance) call(employee, "CHECK_IN", code, employee); }

    private com.monstaring.model.Attendance out(int employee, String code, int by) throws Exception { return (com.monstaring.model.Attendance) call(employee, "CHECK_OUT", code, by); }

    private Inbox inboxOf(int employee, Role role) throws Exception { return inbox.get(new Session("t", employee, "nv", "NV", role, false)); }

    private List<String> kinds(int employee, Role role) throws Exception { return inboxOf(employee, role).messages().stream().map(Inbox.Message::kind).toList(); }

    private static String wrong(String code) { return code.equals("000000") ? "000001" : "000000"; }

    private com.monstaring.model.Attendance edit(int employee, LocalDate day, String in, String out, String reason) throws Exception {
        return attendance.edit(new AttendanceRequest(employee, day, LocalTime.parse(in), out == null ? null : LocalTime.parse(out), reason), MANAGER);
    }

    private void shift(LocalDate day, int... types) throws Exception {
        for (int t : types) schedules.create(new ScheduleRequest(CASHIER, t, day, false));
    }

    private Timesheet sheet() throws Exception { return timesheets.month(MONTH, CASHIER).getFirst(); }

    private Timesheet.Day day(LocalDate d) throws Exception { return sheet().days().stream().filter(x -> x.date().equals(d)).findFirst().orElseThrow(); }

    private static void assertDay(int worked, int outside, int late, int early, int absent, Timesheet.Day d) {
        assertEquals(List.of(worked, outside, late, early, absent), List.of(d.workedMinutes(), d.outsideMinutes(), d.lateMinutes(), d.earlyMinutes(), d.absentShifts()));
    }
}
