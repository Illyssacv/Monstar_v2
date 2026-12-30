package com.monstaring.service;

import com.monstaring.dao.CashDao;
import com.monstaring.db.Database;
import com.monstaring.dto.CloseShiftRequest;
import com.monstaring.dto.OpenShiftRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.CashShift;
import com.monstaring.model.Role;
import com.monstaring.security.Session;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Mở ca, chốt ca và đối chiếu tiền mặt. Tiền vào / ra do {@link OrderService} ghi cùng lúc với hóa đơn. */
@Service
public class CashShiftService {

    private final Database db;
    private final CashDao dao;
    private final Audit audit;
    private final InboxService inbox;
    private final LiveUpdates live;

    public CashShiftService(Database db, CashDao dao, Audit audit, InboxService inbox, LiveUpdates live) {
        this.db = db;
        this.dao = dao;
        this.audit = audit;
        this.inbox = inbox;
        this.live = live;
    }

    public Optional<CashShift> current(int employeeId) throws SQLException {
        return db.run(c -> dao.findOpen(c, employeeId));
    }

    /** Quản lý xem mọi ca, nhân viên chỉ xem ca của mình. */
    public List<CashShift> list(LocalDate from, LocalDate to, Session session) throws SQLException {
        return db.run(c -> dao.search(c, from, to, session.role() == Role.MANAGER ? null : session.employeeId()));
    }

    public CashShift open(OpenShiftRequest r, int employeeId) throws SQLException {
        BigDecimal cash = Validate.nonNegative(Validate.required(r.openingCash(), "Tiền đầu ca"), "Tiền đầu ca");
        return db.tx(c -> {
            Integer id = dao.open(c, employeeId, cash);
            if (id == null) throw ApiException.conflict("Bạn đang có một ca chưa chốt");
            CashShift s = dao.findById(c, id).orElseThrow();
            audit.record(c, "Mở ca thu ngân", s.employeeName(), "tiền đầu ca " + Audit.vnd(cash));
            return s;
        });
    }

    /** Chủ ca tự chốt; ca bị bỏ quên thì quản lý chốt giúp. */
    public CashShift close(int id, CloseShiftRequest r, Session session) throws SQLException {
        BigDecimal counted = Validate.nonNegative(Validate.required(r.countedCash(), "Tiền đếm được"), "Tiền đếm được");
        String note = Validate.maxLength(Validate.trimToNull(r.note()), "Ghi chú", 200);
        CashShift result = db.tx(c -> {
            CashShift s = dao.findById(c, id)
                    .filter(x -> x.employeeId() == session.employeeId() || session.role() == Role.MANAGER)
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy ca thu ngân #" + id));
            if (!dao.close(c, id, session.employeeId(), counted, note)) throw ApiException.conflict("Ca này đã được chốt");
            CashShift closed = dao.findById(c, id).orElseThrow();   // đọc lại sau khi khóa để có đủ mọi hóa đơn
            audit.record(c, "Chốt ca thu ngân", s.employeeName(), "đếm được %s, phải có %s, %s%s".formatted(
                    Audit.vnd(counted), Audit.vnd(closed.expectedCash()), describe(closed.difference()),
                    note == null ? "" : " – " + note));
            if (closed.difference().signum() != 0) {
                inbox.toRole(c, Role.MANAGER, "CASH", "Ca của " + s.employeeName() + " " + describe(closed.difference()),
                        "Đếm được %s, phải có %s%s".formatted(Audit.vnd(counted), Audit.vnd(closed.expectedCash()), note == null ? "" : ". Ghi chú: " + note), "/cash-shift");
            }
            return closed;
        });
        live.publish(Topic.INBOX);
        return result;
    }

    private static String describe(BigDecimal difference) {
        return switch (difference.signum()) {
            case 0 -> "khớp";
            case 1 -> "thừa " + Audit.vnd(difference);
            default -> "thiếu " + Audit.vnd(difference.negate());
        };
    }
}
