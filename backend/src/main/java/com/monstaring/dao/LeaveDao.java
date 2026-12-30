package com.monstaring.dao;

import com.monstaring.model.Leave;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Bảng employee_leaves. */
@Repository
public class LeaveDao {

    private static final String SELECT = """
            SELECT l.id, l.employee_id, e.full_name, l.start_date, l.end_date, l.reason, l.status, m.full_name AS decided_by,
                   l.decision_note, l.created_at,
                   (SELECT count(*) FROM schedules s WHERE s.employee_id = l.employee_id AND s.work_date BETWEEN l.start_date AND l.end_date) AS shifts
            FROM employee_leaves l
            JOIN employees e ON e.id = l.employee_id
            LEFT JOIN employees m ON m.id = l.approved_by
            """;

    /** Đơn chờ duyệt lên trước, rồi tới đơn mới nhất. {@code employeeId} null là mọi người. */
    public List<Leave> findRecent(Connection c, Integer employeeId, int limit) throws SQLException {
        String sql = SELECT + (employeeId == null ? "" : " WHERE l.employee_id = ?") + " ORDER BY (l.status = 'PENDING') DESC, l.id DESC LIMIT ?";
        return query(c, sql, employeeId == null ? List.of(limit) : List.of(employeeId, limit));
    }

    /** Đơn đã duyệt có ngày nằm trong khoảng. */
    public List<Leave> findApproved(Connection c, LocalDate from, LocalDate to, Integer employeeId) throws SQLException {
        String sql = SELECT + " WHERE l.status = 'APPROVED' AND l.start_date <= ? AND l.end_date >= ?" + (employeeId == null ? "" : " AND l.employee_id = ?");
        return query(c, sql, employeeId == null ? List.of(to, from) : List.of(to, from, employeeId));
    }

    /** Đơn đang chờ hoặc đã duyệt có ngày nằm trong khoảng, của mọi người. */
    public List<Leave> findPendingOrApproved(Connection c, LocalDate from, LocalDate to) throws SQLException {
        return query(c, SELECT + " WHERE l.status IN ('PENDING', 'APPROVED') AND l.start_date <= ? AND l.end_date >= ?", List.of(to, from));
    }

    /** Có đơn đang chờ hoặc đã duyệt nào trùng ngày không. */
    public boolean overlaps(Connection c, int employeeId, LocalDate from, LocalDate to) throws SQLException {
        return !query(c, SELECT + " WHERE l.employee_id = ? AND l.status IN ('PENDING', 'APPROVED') AND l.start_date <= ? AND l.end_date >= ?",
                List.of(employeeId, to, from)).isEmpty();
    }

    public Optional<Leave> findById(Connection c, int id) throws SQLException {
        return query(c, SELECT + " WHERE l.id = ?", List.of(id)).stream().findFirst();
    }

    public int insert(Connection c, int employeeId, LocalDate from, LocalDate to, String reason) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO employee_leaves (employee_id, start_date, end_date, reason) VALUES (?, ?, ?, ?) RETURNING id")) {
            ps.setInt(1, employeeId);
            ps.setObject(2, from);
            ps.setObject(3, to);
            ps.setString(4, reason);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Đổi trạng thái chỉ khi đơn vẫn ở {@code from}, nên hai người bấm cùng lúc thì chỉ một người thành công. */
    public boolean changeStatus(Connection c, int id, String from, String to, Integer managerId, String note) throws SQLException {
        String sql = "UPDATE employee_leaves SET status = ?, approved_by = ?, decision_note = ?, decided_at = clock_timestamp() WHERE id = ? AND status = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, to);
            ps.setObject(2, managerId, Types.INTEGER);
            ps.setString(3, note);
            ps.setInt(4, id);
            ps.setString(5, from);
            return ps.executeUpdate() == 1;
        }
    }

    private static List<Leave> query(Connection c, String sql, List<?> params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                List<Leave> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new Leave(rs.getInt("id"), rs.getInt("employee_id"), rs.getString("full_name"),
                            rs.getObject("start_date", LocalDate.class), rs.getObject("end_date", LocalDate.class), rs.getString("reason"),
                            rs.getString("status"), rs.getString("decided_by"), rs.getString("decision_note"), rs.getInt("shifts"),
                            rs.getObject("created_at", OffsetDateTime.class)));
                }
                return list;
            }
        }
    }
}
