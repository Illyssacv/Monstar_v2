package com.monstaring.service;

import com.monstaring.dao.LeaveDao;
import com.monstaring.dao.ScheduleDao;
import com.monstaring.db.Database;
import com.monstaring.dto.ScheduleRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Schedule;
import com.monstaring.model.ShiftType;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/** Phân ca làm việc (thuộc UC-04 Staff Management). */
@Service
public class ScheduleService {

    private final Database db;
    private final ScheduleDao dao;
    private final LeaveDao leaveDao;

    public ScheduleService(Database db, ScheduleDao dao, LeaveDao leaveDao) {
        this.db = db;
        this.dao = dao;
        this.leaveDao = leaveDao;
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
        if (!Boolean.TRUE.equals(r.confirmed()) && !db.run(c -> leaveDao.findApproved(c, date, date, empId)).isEmpty()) {
            throw ApiException.needsConfirmation("Nhân viên này đã được duyệt nghỉ phép ngày đó");
        }
        int id = db.run(c -> dao.insert(c, empId, shiftId, date));
        return list(date, date, empId).stream().filter(s -> s.id() == id).findFirst().orElseThrow();
    }

    public void delete(int id) throws SQLException {
        if (!db.run(c -> dao.delete(c, id))) throw ApiException.notFound("Không tìm thấy lịch #" + id);
    }
}
