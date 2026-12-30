package com.monstaring.service;

import com.monstaring.dao.InboxDao;
import com.monstaring.db.Database;
import com.monstaring.dto.NoticeRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.log.Log;
import com.monstaring.model.Department;
import com.monstaring.model.Inbox;
import com.monstaring.model.Role;
import com.monstaring.security.Session;

import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Hộp thư của từng nhân viên. Thư ghi trong cùng transaction với việc sinh ra nó, nên việc bị rollback thì không có thư;
 * sau khi commit, service gọi nó báo {@code Topic.INBOX} để các máy đang mở hiện thư ngay.
 * Nội dung không kèm tên, số điện thoại hay địa chỉ khách: người nhận bấm vào thư để xem ở màn hình có kiểm tra quyền.
 */
@Service
public class InboxService {

    private static final Log log = Log.of(InboxService.class);
    private static final int SHOWN = 100, KEPT_DAYS = 90;

    private final Database db;
    private final InboxDao dao;
    private final PunchCodes codes;
    private final Audit audit;
    private final LiveUpdates live;

    public InboxService(Database db, InboxDao dao, PunchCodes codes, Audit audit, LiveUpdates live) {
        this.db = db;
        this.dao = dao;
        this.codes = codes;
        this.audit = audit;
        this.live = live;
    }

    /** Gửi mọi nhân viên đang làm có quyền {@code minRole} trở lên. */
    void toRole(Connection c, Role minRole, String kind, String title, String body, String link) throws SQLException {
        dao.insert(c, null, minRole, kind, title, body, link, null);
    }

    /** @param actorId người vừa làm việc này, không cần báo lại cho chính họ */
    void toDepartments(Connection c, List<Department> departments, int actorId, String kind, String title, String body, String link) throws SQLException {
        dao.insertForDepartments(c, departments, actorId, kind, title, Audit.cut(body, 1000), link, null);
    }

    void toEmployee(Connection c, int employeeId, String kind, String title, String body, String link) throws SQLException {
        dao.insert(c, employeeId, Role.ASSISTANT, kind, title, body, link, null);
    }

    /** @return số người nhận; gửi lại cùng requestId thì trả về con số của lần đầu và không gửi thêm */
    public int sendNotice(NoticeRequest r, int senderId) throws SQLException {
        String title = Validate.maxLength(Validate.required(r.title(), "Tiêu đề"), "Tiêu đề", 150);
        String body = Validate.maxLength(Validate.trimToNull(r.body()), "Nội dung", 1000);
        String key = "NOTICE:" + senderId + ":" + Validate.maxLength(Validate.required(r.requestId(), "requestId"), "requestId", 64);
        if (r.employeeIds() != null && r.employeeIds().isEmpty()) throw ApiException.badRequest("Hãy chọn ít nhất một người nhận");
        int count = db.tx(c -> {
            int sent = dao.insertNotice(c, senderId, r.employeeIds(), title, body, key);
            if (sent > 0) {
                audit.record(c, "Gửi thông báo", title, sent + " người nhận" + (body == null ? "" : ": " + body));
                return sent;
            }
            int before = dao.countBySource(c, key);
            if (before == 0) throw ApiException.badRequest("Không có nhân viên đang làm nào để nhận");
            return before;
        });
        live.publish(Topic.INBOX);
        log.info("Quản lý #{} gửi thông báo cho {} người", senderId, count);
        return count;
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
