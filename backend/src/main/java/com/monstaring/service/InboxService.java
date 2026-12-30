package com.monstaring.service;

import com.monstaring.dao.InboxDao;
import com.monstaring.db.Database;
import com.monstaring.model.Inbox;
import com.monstaring.model.Role;
import com.monstaring.security.Session;

import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;

/**
 * Hộp thư của từng nhân viên. Thư ghi trong cùng transaction với việc sinh ra nó, nên việc bị rollback thì không có thư;
 * sau khi commit, service gọi nó báo {@code Topic.INBOX} để các máy đang mở hiện thư ngay.
 * Nội dung không kèm tên, số điện thoại hay địa chỉ khách: người nhận bấm vào thư để xem ở màn hình có kiểm tra quyền.
 */
@Service
public class InboxService {

    private static final int SHOWN = 100, KEPT_DAYS = 90;

    private final Database db;
    private final InboxDao dao;
    private final PunchCodes codes;

    public InboxService(Database db, InboxDao dao, PunchCodes codes) {
        this.db = db;
        this.dao = dao;
        this.codes = codes;
    }

    /** Gửi mọi nhân viên đang làm có quyền {@code minRole} trở lên. */
    void toRole(Connection c, Role minRole, String kind, String title, String body, String link) throws SQLException {
        dao.insert(c, null, minRole, kind, title, body, link, null);
    }

    void toEmployee(Connection c, int employeeId, String kind, String title, String body, String link) throws SQLException {
        dao.insert(c, employeeId, Role.ASSISTANT, kind, title, body, link, null);
    }

    /** Mỗi người chỉ thấy hộp thư và mã vào ca của chính mình. */
    public Inbox get(Session session) throws SQLException {
        return new Inbox(codes.active(session.employeeId()), db.run(c -> dao.find(c, session.employeeId(), session.role(), SHOWN)));
    }

    public void markRead(int employeeId, long id) throws SQLException { mark(employeeId, id, id); }

    /** Tới thư mới nhất mà người dùng đã thấy, nên thư vừa tới lúc bấm vẫn là chưa đọc. */
    public void markAllRead(int employeeId, Long lastId) throws SQLException { mark(employeeId, 0, Validate.required(lastId, "lastId")); }

    private void mark(int employeeId, long from, long to) throws SQLException {
        db.run(c -> {
            dao.markRead(c, employeeId, from, to);
            return null;
        });
    }

    int deleteOld() throws SQLException { return db.run(c -> dao.deleteBefore(c, OffsetDateTime.now().minusDays(KEPT_DAYS))); }
}
