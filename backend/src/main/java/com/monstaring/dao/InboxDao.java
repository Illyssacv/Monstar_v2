package com.monstaring.dao;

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

    /** Mới nhất trước, chỉ những thư mà quyền hiện tại còn được đọc. */
    public List<Message> find(Connection c, int employeeId, Role role, int limit) throws SQLException {
        String sql = """
                SELECT id, kind, title, body, link, created_at, read_at IS NOT NULL FROM inbox_messages
                WHERE employee_id = ? AND min_role = ANY(?) ORDER BY id DESC LIMIT ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, employeeId);
            ps.setArray(2, c.createArrayOf("varchar", Arrays.stream(Role.values()).filter(role::atLeast).map(Role::name).toArray()));
            ps.setInt(3, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<Message> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new Message(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                            rs.getObject(6, OffsetDateTime.class), rs.getBoolean(7)));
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
