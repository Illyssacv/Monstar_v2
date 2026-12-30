package com.monstaring.service;

import com.monstaring.dao.EmployeeDao;
import com.monstaring.dao.LeaveDao;
import com.monstaring.dao.ScheduleDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.log.Log;
import com.monstaring.model.Employee;
import com.monstaring.model.Leave;
import com.monstaring.model.Role;
import com.monstaring.model.Schedule;
import com.monstaring.model.ShiftCover;
import com.monstaring.model.ShiftCover.Candidate;

import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Tìm và xếp người thay ca khi có người nghỉ phép. Hệ thống chỉ báo và gợi ý, quản lý là người quyết định.
 * Ca phân sau khi đơn đã duyệt là do quản lý cố ý (đã xác nhận cảnh báo), nên không tính là cần người thay.
 */
@Service
public class ShiftCoverService {

    private static final Log log = Log.of(ShiftCoverService.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int NAMES_IN_MESSAGE = 3;

    private final Database db;
    private final LiveUpdates live;
    private final ScheduleDao dao;
    private final LeaveDao leaveDao;
    private final EmployeeDao employeeDao;
    private final InboxService inbox;
    private final Audit audit;

    public ShiftCoverService(Database db, LiveUpdates live, ScheduleDao dao, LeaveDao leaveDao, EmployeeDao employeeDao, InboxService inbox, Audit audit) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.leaveDao = leaveDao;
        this.employeeDao = employeeDao;
        this.inbox = inbox;
        this.audit = audit;
    }

    /** Các ca từ hôm nay trở đi đang cần người thay. */
    public List<ShiftCover> uncovered() throws SQLException {
        return db.run(c -> withCandidates(c, dao.findUncovered(c, LocalDate.now())));
    }

    /** Đổi ca sang người thay. Hai quản lý cùng xếp một ca thì chỉ người trước được. */
    public Schedule assign(int scheduleId, Integer employeeId) throws SQLException {
        int newId = Validate.required(employeeId, "Người thay");
        Schedule result = db.tx(c -> {
            employeeDao.lock(c, newId);     // đơn nghỉ của người này đang được duyệt thì đợi xong rồi mới xét
            Schedule old = dao.lockUncovered(c, scheduleId, LocalDate.now())
                    .orElseThrow(() -> ApiException.conflict("Ca này đã có người thay hoặc không còn cần, hãy tải lại"));
            Employee e = employeeDao.findById(c, newId).orElseThrow(() -> ApiException.notFound("Không tìm thấy nhân viên #" + newId));
            if (withCandidates(c, List.of(old)).getFirst().candidates().stream().noneMatch(x -> x.employeeId() == newId)) {
                throw ApiException.conflict(e.fullName() + " không nhận được ca này: đã nghỉ phép, đã có đúng ca này, hoặc tài khoản đã khóa");
            }
            dao.reassign(c, scheduleId, newId);
            audit.record(c, "Xếp người thay ca", describe(old), old.employeeName() + " → " + e.fullName());
            inbox.toEmployee(c, newId, "SCHEDULE", "Bạn có ca làm mới", describe(old) + ", thay " + old.employeeName(), "/attendance");
            inbox.toEmployee(c, old.employeeId(), "SCHEDULE", "Ca của bạn đã có người thay", describe(old) + ": " + e.fullName(), "/attendance");
            return dao.findById(c, scheduleId).orElseThrow();
        });
        live.publish(Topic.STAFF, Topic.INBOX);
        log.info("Ca #{} chuyển sang nhân viên #{}", scheduleId, newId);
        return result;
    }

    /** Có người xin nghỉ: báo quản lý ngay, kèm các ca sẽ trống và người có thể thay, để cân nhắc trước khi duyệt. */
    void leaveRequested(Connection c, Employee e, LocalDate from, LocalDate to, String text) throws SQLException {
        List<Schedule> shifts = upcoming(c, e.id(), from, to);
        String body = shifts.isEmpty() ? text : text + "\nNếu duyệt, cần người thay " + shifts.size() + " ca:\n" + suggestions(c, shifts);
        inbox.toRole(c, Role.MANAGER, "LEAVE", e.fullName() + " xin nghỉ phép", Audit.cut(body, 1000), "/attendance?tab=leaves");
    }

    /** Đơn vừa được duyệt: nhắc quản lý xếp người cho các ca bị trống. */
    void leaveApproved(Connection c, Leave l) throws SQLException {
        List<Schedule> shifts = upcoming(c, l.employeeId(), l.startDate(), l.endDate());
        if (shifts.isEmpty()) return;
        inbox.toRole(c, Role.MANAGER, "SCHEDULE", "Cần người thay " + shifts.size() + " ca của " + l.employeeName(),
                Audit.cut(suggestions(c, shifts), 1000), "/attendance?tab=leaves");
    }

    private List<Schedule> upcoming(Connection c, int employeeId, LocalDate from, LocalDate to) throws SQLException {
        LocalDate today = LocalDate.now(), start = from.isBefore(today) ? today : from;
        return to.isBefore(start) ? List.of() : dao.findByRange(c, start, to, employeeId);
    }

    private String suggestions(Connection c, List<Schedule> shifts) throws SQLException {
        return withCandidates(c, shifts).stream().map(s -> {
            String names = s.candidates().stream().filter(Candidate::suited).limit(NAMES_IN_MESSAGE)
                    .map(x -> x.fullName() + (x.otherShifts().isEmpty() ? "" : " (đã có " + String.join(", ", x.otherShifts()) + ")"))
                    .collect(Collectors.joining(", "));
            return describe(s.shift()) + ". Gợi ý: " + (names.isEmpty() ? "chưa có ai phù hợp" : names);
        }).collect(Collectors.joining("\n"));
    }

    private List<ShiftCover> withCandidates(Connection c, List<Schedule> shifts) throws SQLException {
        if (shifts.isEmpty()) return List.of();
        LocalDate first = shifts.stream().map(Schedule::workDate).min(Comparator.naturalOrder()).orElseThrow().with(DayOfWeek.MONDAY);
        LocalDate last = shifts.stream().map(Schedule::workDate).max(Comparator.naturalOrder()).orElseThrow().with(DayOfWeek.SUNDAY);
        List<Employee> staff = employeeDao.findAll(c, null, false);
        List<Schedule> schedules = dao.findByRange(c, first, last, null);
        List<Leave> leaves = leaveDao.findPendingOrApproved(c, first, last);

        List<ShiftCover> result = new ArrayList<>();
        for (Schedule s : shifts) {
            Employee absent = employeeDao.findById(c, s.employeeId()).orElseThrow();
            List<Candidate> candidates = new ArrayList<>();
            for (Employee e : staff) {
                Candidate x = e.id().equals(absent.id()) ? null : candidate(e, absent, s, schedules, leaves);
                if (x != null) candidates.add(x);
            }
            candidates.sort(Comparator.comparing((Candidate x) -> !x.suited()).thenComparing(x -> x.otherShifts().size())
                    .thenComparing(Candidate::weekShifts).thenComparing(Candidate::fullName));
            result.add(new ShiftCover(s, candidates));
        }
        return result;
    }

    /** @return null nếu người này không thể nhận ca: đã được duyệt nghỉ, hoặc đang có đúng ca đó */
    private static Candidate candidate(Employee e, Employee absent, Schedule s, List<Schedule> schedules, List<Leave> leaves) {
        List<Leave> sameDay = leaves.stream().filter(l -> l.employeeId().equals(e.id())
                && !s.workDate().isBefore(l.startDate()) && !s.workDate().isAfter(l.endDate())).toList();
        if (sameDay.stream().anyMatch(l -> "APPROVED".equals(l.status()))) return null;

        List<Schedule> own = schedules.stream().filter(x -> x.employeeId().equals(e.id())).toList();
        List<Schedule> today = own.stream().filter(x -> x.workDate().equals(s.workDate())).toList();
        if (today.stream().anyMatch(x -> x.shiftTypeId().equals(s.shiftTypeId()))) return null;

        LocalDate monday = s.workDate().with(DayOfWeek.MONDAY);
        int week = (int) own.stream().filter(x -> !x.workDate().isBefore(monday) && x.workDate().isBefore(monday.plusDays(7))).count();
        boolean asking = !sameDay.isEmpty();
        boolean suited = !asking && e.role().atLeast(absent.role())
                && (absent.departments().isEmpty() || !Collections.disjoint(e.departments(), absent.departments()));
        return new Candidate(e.id(), e.fullName(), e.role(), e.departments(), suited, today.stream().map(Schedule::shiftName).toList(), week, asking);
    }

    private static String describe(Schedule s) { return s.shiftName() + " ngày " + DATE.format(s.workDate()); }
}
