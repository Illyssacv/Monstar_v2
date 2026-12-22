package com.monstaring.dao;

import com.monstaring.model.OnlineOrder;

import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class OnlineOrderDao {

    private static final String SELECT = """
            SELECT o.id, oo.tracking_token, o.code, o.status, oo.recipient_name, oo.phone, oo.address,
                   o.note, o.payment_method, o.final_amount, o.created_at
            FROM online_orders oo
            JOIN orders o ON o.id = oo.order_id
            WHERE o.deleted = FALSE
            """;

    public void insert(Connection c, int orderId, String token, String recipientName, String phone, String address)
            throws SQLException {
        String sql = "INSERT INTO online_orders (order_id, tracking_token, recipient_name, phone, address) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            ps.setString(2, token);
            ps.setString(3, recipientName);
            ps.setString(4, phone);
            ps.setString(5, address);
            ps.executeUpdate();
        }
    }

    /** Tài khoản hệ thống đứng tên đơn online (tạo ở database/03_online_shop.sql). */
    public Optional<Integer> findSystemEmployeeId(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM employees WHERE username = 'online-shop'");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Optional.of(rs.getInt(1)) : Optional.empty();
        }
    }

    /**
     * Xếp hàng các request cùng SĐT cho tới hết transaction, để giới hạn số đơn chờ và việc nhận ra
     * đơn gửi lại vẫn đúng khi chúng đến cùng lúc.
     */
    public void lockPhone(Connection c, String phone) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
            ps.setString(1, "online-order:" + phone);
            ps.executeQuery().close();
        }
    }

    public List<Integer> findPendingIdsBefore(Connection c, OffsetDateTime time) throws SQLException {
        String sql = """
                SELECT o.id FROM online_orders oo JOIN orders o ON o.id = oo.order_id
                WHERE o.status = 'PENDING' AND o.deleted = FALSE AND o.created_at < ? ORDER BY o.id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, time);
            try (ResultSet rs = ps.executeQuery()) {
                List<Integer> ids = new ArrayList<>();
                while (rs.next()) ids.add(rs.getInt(1));
                return ids;
            }
        }
    }

    public int countPendingByPhone(Connection c, String phone) throws SQLException {
        String sql = """
                SELECT count(*) FROM online_orders oo JOIN orders o ON o.id = oo.order_id
                WHERE oo.phone = ? AND o.status = 'PENDING' AND o.deleted = FALSE
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, phone);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public Optional<OnlineOrder> findByToken(Connection c, String token) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " AND oo.tracking_token = ?")) {
            ps.setString(1, token);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public Optional<OnlineOrder> findByOrderId(Connection c, int orderId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " AND o.id = ?")) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Đơn chờ xử lý lên trước (cũ nhất trước), rồi tới các đơn đã xong mới nhất. */
    public List<OnlineOrder> findRecent(Connection c, String status, int limit) throws SQLException {
        String sql = SELECT + (status != null ? " AND o.status = ?" : "") + """
                 ORDER BY (o.status = 'PENDING') DESC,
                          CASE WHEN o.status = 'PENDING' THEN o.created_at END,
                          o.created_at DESC
                 LIMIT ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            if (status != null) ps.setString(i++, status);
            ps.setInt(i, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<OnlineOrder> list = new ArrayList<>();
                while (rs.next()) list.add(map(rs));
                return list;
            }
        }
    }

    private OnlineOrder map(ResultSet rs) throws SQLException {
        return new OnlineOrder(
                rs.getInt("id"),
                rs.getString("tracking_token"),
                rs.getString("code"),
                rs.getString("status"),
                rs.getString("recipient_name"),
                rs.getString("phone"),
                rs.getString("address"),
                rs.getString("note"),
                rs.getString("payment_method"),
                rs.getBigDecimal("final_amount"),
                rs.getObject("created_at", OffsetDateTime.class),
                null,
                null);
    }
}
