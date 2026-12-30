package com.monstaring.service;

import com.monstaring.dao.EmployeeDao;
import com.monstaring.dao.LeaveDao;
import com.monstaring.db.Database;
import com.monstaring.dto.LeaveDecision;
import com.monstaring.dto.LeaveRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.log.Log;
import com.monstaring.model.Leave;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Đơn nghỉ phép theo ngày: nhân viên gửi và rút, quản lý duyệt hoặc từ chối. */
@Service
public class LeaveService {

    private static final Log log = Log.of(LeaveService.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Nghỉ ốm đột xuất thì gửi đơn sau được, nhưng không sửa lại công của các tháng quá xa. */
    private static final int MAX_DAYS_BACK = 30;
    private static final int MAX_LENGTH = 60;

    private final Database db;
    private final LiveUpdates live;
    private final LeaveDao dao;
    private final EmployeeDao employeeDao;
    private final Audit audit;
    private final InboxService inbox;
    private final ShiftCoverService covers;
    private final AppointmentService appointments;

    public LeaveService(Database db, LiveUpdates live, LeaveDao dao, EmployeeDao employeeDao, Audit audit, InboxService inbox, ShiftCoverService covers, AppointmentService appointments) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.employeeDao = employeeDao;
        this.audit = audit;
        this.inbox = inbox;
        this.covers = covers;
        this.appointments = appointments;
    }

    public List<Leave> list(Integer employeeId) throws SQLException {
        return db.run(c -> dao.findRecent(c, employeeId, 200));
    }

    public Leave create(LeaveRequest r, int employeeId) throws SQLException {
        LocalDate from = Validate.required(r.startDate(), "Từ ngày"), to = Validate.required(r.endDate(), "Tới ngày");
        String reason = Validate.maxLength(Validate.required(r.reason(), "Lý do"), "Lý do", 255);
        if (to.isBefore(from)) throw ApiException.badRequest("Ngày kết thúc phải sau ngày bắt đầu");
        if (from.isBefore(LocalDate.now().minusDays(MAX_DAYS_BACK))) throw ApiException.badRequest("Chỉ gửi đơn cho ngày nghỉ trong " + MAX_DAYS_BACK + " ngày trở lại đây");
        if (from.plusDays(MAX_LENGTH).isBefore(to)) throw ApiException.badRequest("Mỗi đơn tối đa " + MAX_LENGTH + " ngày");
        int id = db.tx(c -> {
            employeeDao.lock(c, employeeId);        // hai đơn gửi cùng lúc thì đơn sau phải thấy đơn trước
            if (dao.overlaps(c, employeeId, from, to)) throw ApiException.conflict("Bạn đã có đơn nghỉ trùng những ngày này");
            int newId = dao.insert(c, employeeId, from, to, reason);
            covers.leaveRequested(c, employeeDao.findById(c, employeeId).orElseThrow(), from, to, days(from, to) + ". Lý do: " + reason);
            return newId;
        });
        live.publish(Topic.STAFF, Topic.INBOX);
        log.info("Nhân viên #{} gửi đơn nghỉ #{}", employeeId, id);
        return get(id);
    }

    /** Nhân viên rút đơn của mình khi chưa được duyệt. */
    public Leave cancel(int id, int employeeId) throws SQLException {
        Leave l = get(id);
        if (l.employeeId() != employeeId) throw notFound(id);
        if (!db.run(c -> dao.changeStatus(c, id, "PENDING", "CANCELLED", null, null))) {
            throw ApiException.conflict("Đơn đã được xử lý, hãy gặp quản lý nếu muốn đổi");
        }
        live.publish(Topic.STAFF);
        return get(id);
    }

    /** Duyệt hoặc từ chối đơn đang chờ. Từ chối cũng dùng để hủy đơn đã duyệt khi nhân viên đổi lịch. */
    public Leave decide(int id, LeaveDecision r, int managerId) throws SQLException {
        String note = Validate.maxLength(r.approved() ? Validate.trimToNull(r.note()) : Validate.required(r.note(), "Lý do từ chối"), "Ghi chú", 200);
        Leave old = get(id);
        String next = r.approved() ? "APPROVED" : "REJECTED";
        boolean allowed = "PENDING".equals(old.status()) || (!r.approved() && "APPROVED".equals(old.status()));
        db.tx(c -> {
            employeeDao.lock(c, old.employeeId());      // xếp hàng với việc phân ca cho người này
            if (!allowed || !dao.changeStatus(c, id, old.status(), next, managerId, note)) {
                throw ApiException.conflict("Đơn đã được xử lý hoặc đã rút, hãy tải lại");
            }
            audit.record(c, r.approved() ? "Duyệt nghỉ phép" : "Từ chối nghỉ phép", old.employeeName(),
                    days(old.startDate(), old.endDate()) + (note == null ? "" : ": " + note));
            inbox.toEmployee(c, old.employeeId(), "LEAVE", r.approved() ? "Đơn nghỉ phép đã được duyệt"
                    : "PENDING".equals(old.status()) ? "Đơn nghỉ phép bị từ chối" : "Đơn nghỉ phép đã duyệt bị hủy",
                    days(old.startDate(), old.endDate()) + (note == null ? "" : ". Ghi chú: " + note), "/attendance?tab=leaves");
            if (r.approved()) {
                covers.leaveApproved(c, old);
                appointments.leaveApproved(c, old);
            }
            return null;
        });
        live.publish(Topic.STAFF, Topic.INBOX);
        log.info("Đơn nghỉ #{} chuyển sang {}", id, next);
        return get(id);
    }

    private Leave get(int id) throws SQLException {
        return db.run(c -> dao.findById(c, id)).orElseThrow(() -> notFound(id));
    }

    private static String days(LocalDate from, LocalDate to) { return from.equals(to) ? DATE.format(from) : DATE.format(from) + " – " + DATE.format(to); }

    private static ApiException notFound(int id) { return ApiException.notFound("Không tìm thấy đơn nghỉ #" + id); }
}
