package com.monstaring.dao;

import com.monstaring.model.Customer;
import com.monstaring.model.PointEntry;

import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.*;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class CustomerDao {

    /** Tiền hàng khách đã thực trả: không gồm phí giao, phần đã hoàn và hóa đơn đã xóa. Nối tiếp bằng mã khách. */
    private static final String SPENT = """
            SELECT COALESCE(sum(o.total_amount - o.discount
                   - (SELECT COALESCE(sum(r.refund_amount), 0) FROM order_returns r WHERE r.order_id = o.id)), 0)
            FROM orders o WHERE o.status = 'PAID' AND o.deleted = FALSE AND o.customer_id =\s""";

    private static final String SELECT =
            "SELECT id, full_name, phone, email, address, loyalty_points, (" + SPENT + "customers.id) AS total_spent FROM customers WHERE deleted = FALSE";

    public List<Customer> search(Connection c, String keyword) throws SQLException {
        String sql = SELECT + (keyword != null ? " AND (full_name ILIKE ? OR phone LIKE ?)" : "") + " ORDER BY full_name";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            if (keyword != null) {
                ps.setString(1, "%" + keyword + "%");
                ps.setString(2, "%" + keyword + "%");
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<Customer> list = new ArrayList<>();
                while (rs.next()) list.add(map(rs));
                return list;
            }
        }
    }

    public Optional<Customer> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " AND id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public int insert(Connection c, Customer cu) throws SQLException {
        String sql = "INSERT INTO customers (full_name, phone, email, address) VALUES (?, ?, ?, ?) RETURNING id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, cu.fullName());
            ps.setString(2, cu.phone());
            ps.setString(3, cu.email());
            ps.setString(4, cu.address());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /**
     * Khách đặt online: dùng hồ sơ đã có theo SĐT, chưa có thì tạo mới. Không sửa hồ sơ cũ vì
     * SĐT khách nhập trên web chưa được xác minh.
     *
     * @return id khách, hoặc null nếu SĐT thuộc một hồ sơ đã xóa
     */
    public Integer findOrCreateByPhone(Connection c, Customer cu) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO customers (full_name, phone, address) VALUES (?, ?, ?) ON CONFLICT (phone) DO NOTHING")) {
            ps.setString(1, cu.fullName());
            ps.setString(2, cu.phone());
            ps.setString(3, cu.address());
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM customers WHERE phone = ? AND deleted = FALSE")) {
            ps.setString(1, cu.phone());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    public boolean update(Connection c, int id, Customer cu) throws SQLException {
        String sql = "UPDATE customers SET full_name = ?, phone = ?, email = ?, address = ? WHERE id = ? AND deleted = FALSE";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, cu.fullName());
            ps.setString(2, cu.phone());
            ps.setString(3, cu.email());
            ps.setString(4, cu.address());
            ps.setInt(5, id);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean softDelete(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE customers SET deleted = TRUE WHERE id = ? AND deleted = FALSE")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    /** Tổng chi tiêu trước hóa đơn {@code orderId}, để xét hạng lúc bán hóa đơn đó. */
    public BigDecimal spentBefore(Connection c, int id, int orderId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SPENT + "? AND o.id <> ?")) {
            ps.setInt(1, id);
            ps.setInt(2, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getBigDecimal(1);
            }
        }
    }

    /** Khóa hồ sơ tới hết transaction rồi trả về số điểm, để hai quầy không cùng dùng một số điểm. */
    public int lockPoints(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT loyalty_points FROM customers WHERE id = ? FOR UPDATE")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Cộng / trừ điểm và ghi lịch sử. Điểm dừng ở 0: khách đã tiêu mất số điểm cần thu lại thì chỉ thu được phần còn. */
    public void addPoints(Connection c, int id, int orderId, int points, String reason) throws SQLException {
        int before = lockPoints(c, id), after = Math.max(before + points, 0);
        if (after == before) return;
        try (PreparedStatement ps = c.prepareStatement("UPDATE customers SET loyalty_points = ? WHERE id = ?")) {
            ps.setInt(1, after);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO point_entries (customer_id, order_id, change, balance, reason) VALUES (?, ?, ?, ?, ?)")) {
            ps.setInt(1, id);
            ps.setInt(2, orderId);
            ps.setInt(3, after - before);
            ps.setInt(4, after);
            ps.setString(5, reason);
            ps.executeUpdate();
        }
    }

    /** Mới nhất trước. */
    public List<PointEntry> findPoints(Connection c, int id, int limit) throws SQLException {
        String sql = """
                SELECT e.id, e.created_at, o.code, e.change, e.balance, e.reason
                FROM point_entries e LEFT JOIN orders o ON o.id = e.order_id
                WHERE e.customer_id = ? ORDER BY e.id DESC LIMIT ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<PointEntry> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new PointEntry(rs.getInt(1), rs.getObject(2, OffsetDateTime.class), rs.getString(3),
                            rs.getInt(4), rs.getInt(5), rs.getString(6)));
                }
                return list;
            }
        }
    }

    private Customer map(ResultSet rs) throws SQLException {
        return new Customer(rs.getInt("id"), rs.getString("full_name"), rs.getString("phone"),
                rs.getString("email"), rs.getString("address"), rs.getInt("loyalty_points"), rs.getBigDecimal("total_spent"), null);
    }
}
