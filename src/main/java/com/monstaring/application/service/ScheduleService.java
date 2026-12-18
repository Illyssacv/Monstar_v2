package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;
import com.monstaring.application.port.*;
import com.monstaring.application.dto.ScheduleRequest;
import com.monstaring.domain.model.Schedule;
import com.monstaring.domain.model.ShiftType;

import java.time.LocalDate;
import java.util.List;

/** Phân ca làm việc (thuộc UC-04 Staff Management). */
public class ScheduleService {

    private final ScheduleRepository repo;

    public ScheduleService(ScheduleRepository repo) { this.repo = repo; }

    public List<ShiftType> shiftTypes() {
        return repo.findShiftTypes();
    }

    public List<Schedule> list(LocalDate from, LocalDate to, Integer employeeId) {
        if (to.isBefore(from)) throw BusinessException.badRequest("Ngày kết thúc phải sau ngày bắt đầu");
        return repo.findByRange(from, to, employeeId);
    }

    public Schedule create(ScheduleRequest r) {
        int empId = Validate.required(r.employeeId(), "Nhân viên");
        int shiftId = Validate.required(r.shiftTypeId(), "Ca làm");
        LocalDate date = Validate.required(r.workDate(), "Ngày làm");
        int id = repo.insert(empId, shiftId, date);
        return list(date, date, empId).stream().filter(s -> s.id() == id).findFirst().orElseThrow();
    }

    public void delete(int id) {
        if (!repo.delete(id)) throw BusinessException.notFound("Không tìm thấy lịch #" + id);
    }
}
