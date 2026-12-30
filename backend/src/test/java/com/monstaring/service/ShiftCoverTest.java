package com.monstaring.service;

import com.monstaring.dto.EmployeeRequest;
import com.monstaring.dto.LeaveDecision;
import com.monstaring.dto.LeaveRequest;
import com.monstaring.dto.ScheduleRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Department;
import com.monstaring.model.Leave;
import com.monstaring.model.Role;
import com.monstaring.model.Schedule;
import com.monstaring.model.ShiftCover;
import com.monstaring.model.ShiftCover.Candidate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

/** Báo và xếp người thay ca. Nhân viên mẫu: 2 quản lý, 3 thu ngân (bán hàng, đơn online), 4 phụ việc (đóng gói, kiểm kho, giao hàng). */
class ShiftCoverTest extends DatabaseTest {

    private static final int MANAGER = 2, CASHIER = 3, ASSISTANT = 4, MORNING = 1, AFTERNOON = 2;
    /** Thứ Tư tuần sau, để cả tuần đều ở tương lai. */
    private static final LocalDate DAY = LocalDate.now().with(DayOfWeek.WEDNESDAY).plusWeeks(1);
    private static int sequence;

    @Autowired ShiftCoverService covers;
    @Autowired LeaveService leaves;
    @Autowired ScheduleService schedules;
    @Autowired EmployeeService employees;
    @Autowired DailyReport report;

    @BeforeEach
    void clean() throws Exception {
        for (String table : List.of("schedules", "employee_leaves", "inbox_messages")) execute("DELETE FROM " + table);
        execute("UPDATE employees SET status = 'INACTIVE' WHERE username LIKE 'thay%'");
    }

    @Test
    void managerHearsAtRequestAndAtApproval() throws Exception {
        int an = hire("An", Role.CASHIER, Department.SALES);
        shift(CASHIER, MORNING, DAY);
        Leave l = ask(CASHIER, DAY);
        String asked = body(MANAGER, "xin nghỉ phép");
        assertTrue(asked.contains("cần người thay 1 ca") && asked.contains("Gợi ý: An"), asked);
        assertEquals(List.of(), covers.uncovered(), "chưa duyệt thì chưa cần xếp");

        approve(l);
        assertTrue(body(MANAGER, "Cần người thay 1 ca").contains("Ca sáng ngày"));
        assertEquals(0, number("SELECT count(*) FROM inbox_messages WHERE employee_id = " + an), "chưa xếp thì chưa báo người thay");
        assertEquals(1, covers.uncovered().size());
    }

    @Test
    void leaveWithoutShiftsStaysQuiet() throws Exception {
        approve(ask(CASHIER, DAY));
        assertFalse(body(MANAGER, "xin nghỉ phép").contains("người thay"));
        assertEquals(0, number("SELECT count(*) FROM inbox_messages WHERE title LIKE 'Cần người thay%'"));
    }

    @Test
    void suggestsTheRightPeopleFirst() throws Exception {
        int busy = hire("Bận", Role.CASHIER, Department.SALES), free = hire("Rảnh", Role.CASHIER, Department.ONLINE), few = hire("Ít ca", Role.CASHIER, Department.SALES);
        int same = hire("Trùng ca", Role.CASHIER, Department.SALES), away = hire("Đã nghỉ", Role.CASHIER, Department.SALES), asking = hire("Đang xin", Role.CASHIER, Department.SALES);
        int other = hire("Khác việc", Role.CASHIER, Department.DELIVERY);
        shift(CASHIER, MORNING, DAY);
        shift(busy, AFTERNOON, DAY);
        shift(few, MORNING, DAY.plusDays(1));
        shift(same, MORNING, DAY);
        approve(ask(away, DAY));
        ask(asking, DAY);
        approve(ask(CASHIER, DAY));

        List<Candidate> list = covers.uncovered().getFirst().candidates();
        List<Integer> suited = list.stream().filter(Candidate::suited).map(Candidate::employeeId).toList();
        assertEquals(List.of(free, few, busy), suited, "rảnh cả ngày và ít ca trong tuần lên trước");
        assertEquals(suited, list.stream().map(Candidate::employeeId).limit(3).toList());
        List<Integer> all = list.stream().map(Candidate::employeeId).toList();
        assertTrue(all.containsAll(List.of(asking, other, ASSISTANT)), "người chưa hợp vẫn chọn được");
        for (int id : List.of(same, away, CASHIER)) assertFalse(all.contains(id));
    }

    @Test
    void assigningMovesTheShiftAndTellsBoth() throws Exception {
        int an = hire("An", Role.CASHIER, Department.SALES), binh = hire("Bình", Role.CASHIER, Department.SALES);
        Schedule s = shift(CASHIER, MORNING, DAY);
        approve(ask(CASHIER, DAY));
        assertEquals(an, covers.assign(s.id(), an).employeeId());
        assertEquals(List.of(), covers.uncovered());
        assertEquals(List.of(), schedules.list(DAY, DAY, CASHIER));
        assertTrue(body(an, "ca làm mới").contains("thay "));
        assertTrue(body(CASHIER, "đã có người thay").contains("An"));
        assertEquals(409, assertThrows(ApiException.class, () -> covers.assign(s.id(), binh)).getStatus());
    }

    @Test
    void replacementOnLeaveCannotBeChosenAndMayNeedCoverToo() throws Exception {
        int an = hire("An", Role.CASHIER, Department.SALES);
        Schedule s = shift(CASHIER, MORNING, DAY);
        approve(ask(CASHIER, DAY));
        covers.assign(s.id(), an);
        approve(ask(an, DAY));      // người thay lại xin nghỉ
        assertEquals(List.of(an), covers.uncovered().stream().map(x -> x.shift().employeeId()).toList());
        assertEquals(409, assertThrows(ApiException.class, () -> covers.assign(s.id(), CASHIER)).getStatus(), "người gốc vẫn đang nghỉ");
    }

    @Test
    void undoAndDeliberateShiftsNeedNoCover() throws Exception {
        shift(CASHIER, MORNING, DAY);
        Leave l = ask(CASHIER, DAY);
        approve(l);
        schedules.create(new ScheduleRequest(CASHIER, AFTERNOON, DAY, true));        // quản lý cố ý phân sau khi duyệt
        assertEquals(List.of(MORNING), covers.uncovered().stream().map(x -> x.shift().shiftTypeId()).toList());
        execute("DELETE FROM inbox_messages");
        report.send(LocalDate.now().minusDays(1));
        assertTrue(body(MANAGER, "Báo cáo ngày").contains("Còn 1 ca sắp tới chưa có người thay"));
        leaves.decide(l.id(), new LeaveDecision(false, "Đổi lịch"), MANAGER);
        assertEquals(List.of(), covers.uncovered());
    }

    @Test
    void twoManagersAtOnceFillItOnce() throws Exception {
        int an = hire("An", Role.CASHIER, Department.SALES), binh = hire("Bình", Role.CASHIER, Department.SALES);
        Schedule s = shift(CASHIER, MORNING, DAY);
        approve(ask(CASHIER, DAY));
        List<Callable<Object>> work = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            int who = i % 2 == 0 ? an : binh;
            work.add(() -> covers.assign(s.id(), who));
        }
        assertEquals(1, succeeded(work));
        assertEquals(1, number("SELECT count(*) FROM inbox_messages WHERE title = 'Bạn có ca làm mới' AND body LIKE '%thay%'"));
    }

    /** Duyệt nghỉ cho người sắp được xếp thay: hoặc bị từ chối, hoặc ca đó phải hiện là lại cần người thay. */
    @Test
    void assigningWhileReplacementLeaveIsApprovedIsNeverLost() throws Exception {
        for (int round = 0; round < 8; round++) {
            clean();
            int an = hire("An", Role.CASHIER, Department.SALES);
            Schedule s = shift(CASHIER, MORNING, DAY);
            approve(ask(CASHIER, DAY));
            Leave l = ask(an, DAY);
            List<Callable<Object>> work = List.of(() -> covers.assign(s.id(), an), () -> leaves.decide(l.id(), new LeaveDecision(true, null), MANAGER));
            assertTrue(succeeded(work) >= 1);
            assertEquals(1, covers.uncovered().size(), "vòng " + round);
        }
    }

    // ---------- Helper ----------

    private static int succeeded(List<Callable<Object>> work) throws Exception {
        int ok = 0;
        try (var pool = Executors.newFixedThreadPool(work.size())) {
            for (var f : pool.invokeAll(work)) {
                try { f.get(); ok++; } catch (ExecutionException e) { assertInstanceOf(ApiException.class, e.getCause(), () -> String.valueOf(e.getCause())); }
            }
        }
        return ok;
    }

    private int hire(String name, Role role, Department... departments) throws Exception {
        return employees.create(new EmployeeRequest(name, "thay" + ++sequence, "Matkhau-thu-99", role, null, null, "ACTIVE", List.of(departments))).id();
    }

    private Schedule shift(int employee, int type, LocalDate day) throws Exception { return schedules.create(new ScheduleRequest(employee, type, day, false)); }

    private Leave ask(int employee, LocalDate day) throws Exception { return leaves.create(new LeaveRequest(day, day, "Việc nhà"), employee); }

    private void approve(Leave l) throws Exception { leaves.decide(l.id(), new LeaveDecision(true, null), MANAGER); }

    /** Nội dung thư mới nhất có tiêu đề chứa chữ này. */
    private String body(int employee, String title) throws Exception {
        return db.run(c -> {
            try (var ps = c.prepareStatement("SELECT body FROM inbox_messages WHERE employee_id = ? AND title LIKE ? ORDER BY id DESC LIMIT 1")) {
                ps.setInt(1, employee);
                ps.setString(2, "%" + title + "%");
                try (var rs = ps.executeQuery()) {
                    assertTrue(rs.next(), "không có thư: " + title);
                    return rs.getString(1);
                }
            }
        });
    }
}
