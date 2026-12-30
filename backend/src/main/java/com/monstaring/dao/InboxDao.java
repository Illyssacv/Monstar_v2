package com.monstaring.dao;

import com.monstaring.model.Department;
import com.monstaring.model.Inbox.Message;
import com.monstaring.model.Role;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Bảng inbox_messages. */
@Repository
public class InboxDao {

    /**
     * Gửi cho một nhân viên, hoặc mọi người có quyền {@code minRole} trở lên khi {@code employeeId} null. Bỏ qua tài khoản đã khóa.
     *
     * @param sourceKey null, hoặc khóa để mỗi người chỉ nhận một lần
     * @return số người nhận được
     */
    public int insert(Connection c, Integer employeeId, Role minRole, String kind, String title, String body, String link, String sourceKey) throws SQLException {
        String sql = """
                INSERT INTO inbox_messages (employee_id, min_role, kind, title, body, link, source_key)
                SELECT id, ?, ?, ?, ?, ?, ? FROM employees
                WHERE status = 'ACTIVE' AND username <> 'online-shop' AND role = ANY(?)
                """ + (employeeId == null ? "" : " AND id = ?") + " ORDER BY id ON CONFLICT (employee_id, source_key) DO NOTHING";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            String[] text = {minRole.name(), kind, title, body, link, sourceKey};
            for (int i = 0; i < text.length; i++) ps.setString(i + 1, text[i]);
            ps.setArray(7, c.createArrayOf("varchar", Arrays.stream(Role.values()).filter(r -> r.atLeast(minRole)).map(Role::name).toArray()));
            if (employeeId != null) ps.setInt(8, employeeId);
            return ps.executeUpdate();
        }
    }

    /**
     * Gửi mọi người đang làm thuộc ít nhất một trong các bộ phận, mỗi người một thư.
     *
     * @param exceptId  người không cần nhận, null là gửi tất cả
     * @param sourceKey null, hoặc khóa để mỗi người chỉ nhận một lần
     * @return số người nhận được
     */
    public int insertForDepartments(Connection c, List<Department> departments, Integer exceptId, String kind, String title, String body, String link, String sourceKey) throws SQLException {
        String sql = """
                INSERT INTO inbox_messages (employee_id, min_role, kind, title, body, link, source_key)
                SELECT id, 'ASSISTANT', ?, ?, ?, ?, ? FROM employees
                WHERE status = 'ACTIVE' AND departments && ? AND id IS DISTINCT FROM ? ORDER BY id ON CONFLICT (employee_id, source_key) DO NOTHING
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            String[] text = {kind, title, body, link, sourceKey};
            for (int i = 0; i < text.length; i++) ps.setString(i + 1, text[i]);
            ps.setArray(6, c.createArrayOf("varchar", departments.stream().map(Department::name).toArray()));
            ps.setObject(7, exceptId, Types.INTEGER);
            return ps.executeUpdate();
        }
    }

    /**
     * Thông báo do quản lý viết, không gửi cho chính người viết.
     *
     * @param employeeIds null là mọi nhân viên đang làm
     * @return số người vừa nhận, 0 nếu {@code sourceKey} đã gửi trước đó
     */
    public int insertNotice(Connection c, int senderId, List<Integer> employeeIds, String title, String body, String sourceKey) throws SQLException {
        String sql = """
                INSERT INTO inbox_messages (employee_id, min_role, kind, title, body, sent_by, source_key)
                SELECT id, 'ASSISTANT', 'NOTICE', ?, ?, ?, ? FROM employees
                WHERE status = 'ACTIVE' AND username <> 'online-shop' AND id <> ?
                """ + (employeeIds == null ? "" : " AND id = ANY(?)") + " ORDER BY id ON CONFLICT (employee_id, source_key) DO NOTHING";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, title);
            ps.setString(2, body);
            ps.setInt(3, senderId);
            ps.setString(4, sourceKey);
            ps.setInt(5, senderId);
            if (employeeIds != null) ps.setArray(6, c.createArrayOf("integer", employeeIds.toArray()));
            return ps.executeUpdate();
        }
    }

    /** Số người đã nhận thư có khóa này. */
    public int countBySource(Connection c, String sourceKey) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT count(*) FROM inbox_messages WHERE source_key = ?")) {
            ps.setString(1, sourceKey);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Mới nhất trước, chỉ những thư mà quyền hiện tại còn được đọc. */
    public List<Message> find(Connection c, int employeeId, Role role, int limit) throws SQLException {
        String sql = """
                SELECT m.id, m.kind, m.title, m.body, m.link, s.full_name, m.created_at, m.read_at IS NOT NULL
                FROM inbox_messages m LEFT JOIN employees s ON s.id = m.sent_by
                WHERE m.employee_id = ? AND m.min_role = ANY(?) ORDER BY m.id DESC LIMIT ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, employeeId);
            ps.setArray(2, c.createArrayOf("varchar", Arrays.stream(Role.values()).filter(role::atLeast).map(Role::name).toArray()));
            ps.setInt(3, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<Message> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new Message(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                            rs.getString(6), rs.getObject(7, OffsetDateTime.class), rs.getBoolean(8)));
                }
                return list;
            }
        }
    }

    /** Đánh dấu đã đọc các thư của người này có id trong khoảng. */
    public void markRead(Connection c, int employeeId, long fromId, long toId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE inbox_messages SET read_at = now() WHERE employee_id = ? AND id BETWEEN ? AND ? AND read_at IS NULL")) {
            ps.setInt(1, employeeId);
            ps.setLong(2, fromId);
            ps.setLong(3, toId);
            ps.executeUpdate();
        }
    }

    public int deleteBefore(Connection c, OffsetDateTime time) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM inbox_messages WHERE created_at < ?")) {
            ps.setObject(1, time);
            return ps.executeUpdate();
        }
    }
}
