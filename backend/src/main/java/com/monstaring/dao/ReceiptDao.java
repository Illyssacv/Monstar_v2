package com.monstaring.dao;

import com.monstaring.model.Receipt;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Bảng stock_receipts, các dòng của phiếu nằm ở stock_batches. */
@Repository
public class ReceiptDao {

    private static final String SELECT = """
            SELECT r.id, 'PN' || lpad(r.id::text, 6, '0') AS code, r.supplier_id, s.name AS supplier_name, e.full_name AS employee_name,
                   (SELECT COALESCE(sum(b.quantity * b.unit_cost), 0) FROM stock_batches b WHERE b.receipt_id = r.id) AS total_cost,
                   (SELECT count(*) FROM stock_batches b WHERE b.receipt_id = r.id) AS item_count,
                   r.note, r.created_at, r.cancelled_at
            FROM stock_receipts r
            JOIN employees e ON e.id = r.employee_id
            LEFT JOIN suppliers s ON s.id = r.supplier_id
            """;

    public int insert(Connection c, Integer supplierId, int employeeId, String note) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO stock_receipts (supplier_id, employee_id, note) VALUES (?, ?, ?) RETURNING id")) {
            ps.setObject(1, supplierId, Types.INTEGER);
            ps.setInt(2, employeeId);
            ps.setString(3, note);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Mới nhất trước. */
    public List<Receipt> findRecent(Connection c, int limit) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " ORDER BY r.id DESC LIMIT ?")) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<Receipt> list = new ArrayList<>();
                while (rs.next()) list.add(map(rs));
                return list;
            }
        }
    }

    public Optional<Receipt> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE r.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** @return false nếu phiếu đã hủy trước đó */
    public boolean cancel(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE stock_receipts SET cancelled_at = now() WHERE id = ? AND cancelled_at IS NULL")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    private static Receipt map(ResultSet rs) throws SQLException {
        return new Receipt(rs.getInt("id"), rs.getString("code"), (Integer) rs.getObject("supplier_id"), rs.getString("supplier_name"),
                rs.getString("employee_name"), rs.getBigDecimal("total_cost"), rs.getInt("item_count"), rs.getString("note"),
                rs.getObject("created_at", OffsetDateTime.class), rs.getObject("cancelled_at", OffsetDateTime.class), null);
    }
}
