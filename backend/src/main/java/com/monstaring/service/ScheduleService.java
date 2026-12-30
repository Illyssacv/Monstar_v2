package com.monstaring.service;

import com.monstaring.dao.EmployeeDao;
import com.monstaring.dao.LeaveDao;
import com.monstaring.dao.ScheduleDao;
import com.monstaring.db.Database;
import com.monstaring.dto.ScheduleRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.Schedule;
import com.monstaring.model.ShiftType;

import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Phân ca làm việc (thuộc UC-04 Staff Management). */
@Service
public class ScheduleService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Database db;
    private final ScheduleDao dao;
    private final LeaveDao leaveDao;
    private final EmployeeDao employeeDao;
    private final InboxService inbox;
    private final LiveUpdates live;

    public ScheduleService(Database db, ScheduleDao dao, LeaveDao leaveDao, EmployeeDao employeeDao, InboxService inbox, LiveUpdates live) {
        this.db = db;
        this.dao = dao;
        this.leaveDao = leaveDao;
        this.employeeDao = employeeDao;
        this.inbox = inbox;
        this.live = live;
    }

    public List<ShiftType> shiftTypes() throws SQLException {
        return db.run(dao::findShiftTypes);
    }

    public List<Schedule> list(LocalDate from, LocalDate to, Integer employeeId) throws SQLException {
        if (to.isBefore(from)) throw ApiException.badRequest("Ngày kết thúc phải sau ngày bắt đầu");
        return db.run(c -> dao.findByRange(c, from, to, employeeId));
    }

    public Schedule create(ScheduleRequest r) throws SQLException {
        int empId = Validate.required(r.employeeId(), "Nhân viên");
        int shiftId = Validate.required(r.shiftTypeId(), "Ca làm");
        LocalDate date = Validate.required(r.workDate(), "Ngày làm");
        Schedule created = db.tx(c -> {
            employeeDao.lock(c, empId);     // đơn nghỉ đang được duyệt thì đợi xong rồi mới xét
            if (!Boolean.TRUE.equals(r.confirmed()) && !leaveDao.findApproved(c, date, date, empId).isEmpty()) {
                throw ApiException.needsConfirmation("Nhân viên này đã được duyệt nghỉ phép ngày đó");
            }
            Schedule s = dao.findById(c, dao.insert(c, empId, shiftId, date)).orElseThrow();
            notifyEmployee(c, "Bạn có ca làm mới", s);
            return s;
        });
        live.publish(Topic.STAFF, Topic.INBOX);
        return created;
    }

    public void delete(int id) throws SQLException {
        db.tx(c -> {
            Schedule s = dao.findById(c, id).orElse(null);
            if (s == null || !dao.delete(c, id)) throw ApiException.notFound("Không tìm thấy lịch #" + id);
            notifyEmployee(c, "Ca làm đã bị xóa", s);
            return null;
        });
        live.publish(Topic.STAFF, Topic.INBOX);
    }

    /** Ca của ngày đã qua thì quản lý chỉ đang bổ sung sổ sách, không cần báo. */
    private void notifyEmployee(Connection c, String title, Schedule s) throws SQLException {
        if (s.workDate().isBefore(LocalDate.now())) return;
        inbox.toEmployee(c, s.employeeId(), "SCHEDULE", title,
                "%s ngày %s, %s–%s".formatted(s.shiftName(), DATE.format(s.workDate()), s.startTime(), s.endTime()), "/attendance");
    }
}
