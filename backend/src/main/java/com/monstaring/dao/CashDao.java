package com.monstaring.dao;

import com.monstaring.model.CashShift;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Bảng cash_shifts (ca thu ngân) và cash_entries (tiền mặt vào / ra). */
@Repository
public class CashDao {

    private static final String SELECT = """
            SELECT s.id, s.employee_id, e.full_name, s.opened_at, s.opening_cash, t.cash_in, t.cash_out,
                   s.opening_cash + t.cash_in - t.cash_out AS expected, s.closed_at, b.full_name AS closed_by_name,
                   s.counted_cash, s.counted_cash - (s.opening_cash + t.cash_in - t.cash_out) AS difference, s.note
            FROM cash_shifts s
            JOIN employees e ON e.id = s.employee_id
            LEFT JOIN employees b ON b.id = s.closed_by
            CROSS JOIN LATERAL (
                SELECT COALESCE(sum(amount) FILTER (WHERE amount > 0), 0) AS cash_in,
                       COALESCE(-sum(amount) FILTER (WHERE amount < 0), 0) AS cash_out
                FROM cash_entries WHERE shift_id = s.id) t
            """;

    /**
     * Ghi tiền mặt vào ca đang mở của nhân viên. FOR SHARE giữ ca không bị chốt cho tới khi transaction này xong,
     * nên số tiền lúc chốt không bao giờ thiếu hóa đơn đang thanh toán dở.
     */
    public void addEntry(Connection c, int employeeId, int orderId, BigDecimal amount) throws SQLException {
        Integer shiftId = null;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id FROM cash_shifts WHERE employee_id = ? AND closed_at IS NULL FOR SHARE")) {
            ps.setInt(1, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) shiftId = rs.getInt(1);
            }
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO cash_entries (shift_id, employee_id, order_id, amount) VALUES (?, ?, ?, ?)")) {
            ps.setObject(1, shiftId, Types.INTEGER);
            ps.setInt(2, employeeId);
            ps.setInt(3, orderId);
            ps.setBigDecimal(4, amount);
            ps.executeUpdate();
        }
    }

    /** Trả về null nếu nhân viên đang có ca chưa chốt. */
    public Integer open(Connection c, int employeeId, BigDecimal openingCash) throws SQLException {
        String sql = """
                INSERT INTO cash_shifts (employee_id, opening_cash) VALUES (?, ?)
                ON CONFLICT (employee_id) WHERE closed_at IS NULL DO NOTHING RETURNING id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, employeeId);
            ps.setBigDecimal(2, openingCash);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    /** Chờ các hóa đơn đang ghi vào ca này xong rồi mới chốt. Trả về false nếu ca đã chốt trước đó. */
    public boolean close(Connection c, int id, int closedBy, BigDecimal countedCash, String note) throws SQLException {
        String sql = "UPDATE cash_shifts SET closed_at = now(), closed_by = ?, counted_cash = ?, note = ? WHERE id = ? AND closed_at IS NULL";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, closedBy);
            ps.setBigDecimal(2, countedCash);
            ps.setString(3, note);
            ps.setInt(4, id);
            return ps.executeUpdate() == 1;
        }
    }

    public Optional<CashShift> findOpen(Connection c, int employeeId) throws SQLException {
        return query(c, "WHERE s.employee_id = ? AND s.closed_at IS NULL", employeeId).stream().findFirst();
    }

    public Optional<CashShift> findById(Connection c, int id) throws SQLException {
        return query(c, "WHERE s.id = ?", id).stream().findFirst();
    }

    /** Các ca mở trong khoảng ngày, và mọi ca chưa chốt. {@code employeeId} null: của mọi người. */
    public List<CashShift> search(Connection c, LocalDate from, LocalDate to, Integer employeeId) throws SQLException {
        String where = "WHERE (s.opened_at::date BETWEEN ? AND ? OR s.closed_at IS NULL)";
        String order = " ORDER BY s.closed_at IS NOT NULL, s.opened_at DESC LIMIT 200";
        return employeeId == null ? query(c, where + order, from, to)
                : query(c, where + " AND s.employee_id = ?" + order, from, to, employeeId);
    }

    private static List<CashShift> query(Connection c, String where, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + where)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                List<CashShift> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new CashShift(rs.getInt("id"), rs.getInt("employee_id"), rs.getString("full_name"),
                            rs.getObject("opened_at", OffsetDateTime.class), rs.getBigDecimal("opening_cash"),
                            rs.getBigDecimal("cash_in"), rs.getBigDecimal("cash_out"), rs.getBigDecimal("expected"),
                            rs.getObject("closed_at", OffsetDateTime.class), rs.getString("closed_by_name"),
                            rs.getBigDecimal("counted_cash"), rs.getBigDecimal("difference"), rs.getString("note")));
                }
                return list;
            }
        }
    }
}
