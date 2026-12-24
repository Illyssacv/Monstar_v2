package com.monstaring.dao;

import com.monstaring.model.AuditEntry;
import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Repository
public class AuditDao {

    public void insert(Connection c, Integer employeeId, String username, String action, String target, String detail)
            throws SQLException {
        String sql = "INSERT INTO audit_log (employee_id, username, action, target, detail) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, employeeId, Types.INTEGER);
            ps.setString(2, username);
            ps.setString(3, action);
            ps.setString(4, target);
            ps.setString(5, detail);
            ps.executeUpdate();
        }
    }

    /** Mới nhất trước, tối đa 500 dòng. */
    public List<AuditEntry> search(Connection c, LocalDate from, LocalDate to, String keyword) throws SQLException {
        String sql = """
                SELECT created_at, username, action, target, detail FROM audit_log
                WHERE created_at::date BETWEEN ? AND ?
                """ + (keyword == null ? "" : " AND concat_ws(' ', username, action, target, detail) ILIKE ?")
                + " ORDER BY id DESC LIMIT 500";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, from);
            ps.setObject(2, to);
            if (keyword != null) ps.setString(3, "%" + keyword + "%");
            try (ResultSet rs = ps.executeQuery()) {
                List<AuditEntry> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new AuditEntry(rs.getObject(1, OffsetDateTime.class), rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getString(5)));
                }
                return list;
            }
        }
    }
}
