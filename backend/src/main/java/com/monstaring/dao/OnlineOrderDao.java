package com.monstaring.dao;

import com.monstaring.model.OnlineOrder;
import com.monstaring.model.OrderStatus;
import com.monstaring.model.OrderUpdate;
import com.monstaring.model.Shipment;
import com.monstaring.model.StatusStep;

import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class OnlineOrderDao {

    private static final String SELECT = """
            SELECT o.id, oo.tracking_token, o.code, o.status, oo.recipient_name, oo.phone, oo.address,
                   o.note, o.payment_method, o.final_amount - o.total_amount + o.discount AS shipping_fee,
                   o.discount, v.code AS voucher_code,
                   o.final_amount, o.created_at, h.note AS cancel_reason,
                   oo.carrier, oo.carrier_phone, oo.tracking_code, oo.tracking_url, oo.attention, oo.packed_at
            FROM online_orders oo
            JOIN orders o ON o.id = oo.order_id
            LEFT JOIN vouchers v ON v.id = o.voucher_id
            LEFT JOIN online_order_history h ON h.order_id = o.id AND h.status = 'CANCELLED'
            WHERE o.deleted = FALSE
            """;

    public void insert(Connection c, int orderId, String token, String recipientName, String phone, String address, Long accountId)
            throws SQLException {
        String sql = "INSERT INTO online_orders (order_id, tracking_token, recipient_name, phone, address, account_id) VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            ps.setString(2, token);
            ps.setString(3, recipientName);
            ps.setString(4, phone);
            ps.setString(5, address);
            ps.setObject(6, accountId, Types.BIGINT);
            ps.executeUpdate();
        }
    }

    /** Đơn giao qua hãng vận chuyển: tiền thu hộ do hãng chuyển khoản, không vào ngăn tiền của cửa hàng. */
    public boolean hasTrackingCode(Connection c, int orderId) throws SQLException {
        String sql = "SELECT 1 FROM online_orders WHERE order_id = ? AND tracking_code IS NOT NULL";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public void addHistory(Connection c, int orderId, String status, String note, int employeeId) throws SQLException {
        String sql = "INSERT INTO online_order_history (order_id, status, note, employee_id) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            ps.setString(2, status);
            ps.setString(3, note);
            ps.setInt(4, employeeId);
            ps.executeUpdate();
        }
    }

    public List<StatusStep> findHistory(Connection c, int orderId) throws SQLException {
        String sql = "SELECT status, created_at FROM online_order_history WHERE order_id = ? ORDER BY created_at";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                List<StatusStep> list = new ArrayList<>();
                while (rs.next()) list.add(new StatusStep(rs.getString(1), rs.getObject(2, OffsetDateTime.class)));
                return list;
            }
        }
    }

    /** Lưu người giao. Trả về false nếu đơn đã xong hoặc đã hủy. */
    public boolean updateShipment(Connection c, int orderId, Shipment s) throws SQLException {
        String sql = """
                UPDATE online_orders oo SET carrier = ?, carrier_phone = ?, tracking_code = ?, tracking_url = ?,
                       attention = NULL
                FROM orders o WHERE o.id = oo.order_id AND oo.order_id = ? AND o.deleted = FALSE
                """ + OrderDao.OPEN_ONLY;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, s.carrier());
            ps.setString(2, s.phone());
            ps.setString(3, s.trackingCode());
            ps.setString(4, s.trackingUrl());
            ps.setInt(5, orderId);
            return ps.executeUpdate() == 1;
        }
    }

    /** Thêm mốc tiến độ. Trả về false nếu đơn đã xong hoặc đã hủy. */
    public boolean addUpdate(Connection c, int orderId, String message, int employeeId) throws SQLException {
        String sql = """
                INSERT INTO online_order_updates (order_id, message, employee_id)
                SELECT oo.order_id, ?, ? FROM online_orders oo JOIN orders o ON o.id = oo.order_id
                WHERE oo.order_id = ? AND o.deleted = FALSE
                """ + OrderDao.OPEN_ONLY;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, message);
            ps.setInt(2, employeeId);
            ps.setInt(3, orderId);
            return ps.executeUpdate() == 1;
        }
    }

    /** Đơn đang giao có mã vận đơn, để tra trạng thái với hãng. */
    public record TrackedOrder(int orderId, String trackingCode) {}

    public List<TrackedOrder> findTracked(Connection c, String carrier) throws SQLException {
        String sql = """
                SELECT oo.order_id, oo.tracking_code FROM online_orders oo JOIN orders o ON o.id = oo.order_id
                WHERE lower(oo.carrier) = lower(?) AND oo.tracking_code IS NOT NULL AND o.deleted = FALSE
                """ + OrderDao.OPEN_ONLY + " ORDER BY oo.order_id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, carrier);
            try (ResultSet rs = ps.executeQuery()) {
                List<TrackedOrder> list = new ArrayList<>();
                while (rs.next()) list.add(new TrackedOrder(rs.getInt(1), rs.getString(2)));
                return list;
            }
        }
    }

    /**
     * Tìm đơn chưa xong theo tin của hãng. Mã vận đơn đầy đủ có dạng "S1.A1.17373471", nhân viên có thể
     * chỉ nhập phần cuối. Khớp theo mã đơn của cửa hàng mà chưa có vận đơn thì ghi luôn hãng và mã.
     */
    public Optional<Integer> findOpenByLabel(Connection c, String carrier, String label, String orderCode) throws SQLException {
        String sql = """
                SELECT oo.order_id, oo.tracking_code IS NULL FROM online_orders oo JOIN orders o ON o.id = oo.order_id
                WHERE o.deleted = FALSE AND (o.code = ? OR (lower(oo.carrier) = lower(?)
                      AND (oo.tracking_code = ? OR right(?, length(oo.tracking_code) + 1) = '.' || oo.tracking_code)))
                """ + OrderDao.OPEN_ONLY + " ORDER BY (o.code = ?) DESC LIMIT 1";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, orderCode);
            ps.setString(2, carrier);
            ps.setString(3, label);
            ps.setString(4, label);
            ps.setString(5, orderCode);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                int id = rs.getInt(1);
                if (rs.getBoolean(2) && !label.isEmpty()) updateShipment(c, id, new Shipment(carrier, null, label, null));
                return Optional.of(id);
            }
        }
    }

    /** @return false nếu tin này đã ghi rồi */
    public boolean addCarrierUpdate(Connection c, int orderId, String key, String message, int employeeId) throws SQLException {
        String sql = """
                INSERT INTO online_order_updates (order_id, message, employee_id, source_key) VALUES (?, ?, ?, ?)
                ON CONFLICT (order_id, source_key) DO NOTHING
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            ps.setString(2, message);
            ps.setInt(3, employeeId);
            ps.setString(4, key);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean hasCarrierUpdate(Connection c, int orderId, String key) throws SQLException {
        String sql = "SELECT 1 FROM online_order_updates WHERE order_id = ? AND source_key = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            ps.setString(2, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public void setAttention(Connection c, int orderId, String text) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE online_orders SET attention = ? WHERE order_id = ?")) {
            ps.setString(1, text);
            ps.setInt(2, orderId);
            ps.executeUpdate();
        }
    }

    /** Mới nhất trước. */
    public List<OrderUpdate> findUpdates(Connection c, int orderId) throws SQLException {
        String sql = "SELECT message, created_at FROM online_order_updates WHERE order_id = ? ORDER BY id DESC";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                List<OrderUpdate> list = new ArrayList<>();
                while (rs.next()) list.add(new OrderUpdate(rs.getString(1), rs.getObject(2, OffsetDateTime.class)));
                return list;
            }
        }
    }

    /** Tài khoản hệ thống đứng tên đơn online (tạo ở db/migration/V2__online_shop.sql). */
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

    /** Đơn chưa xong lên trước (cũ nhất trước), rồi tới các đơn đã xong mới nhất. */
    public List<OnlineOrder> findRecent(Connection c, String status, int limit) throws SQLException {
        boolean open = OrderStatus.OPEN.equals(status);
        String sql = SELECT + (open ? OrderDao.OPEN_ONLY : status != null ? " AND o.status = ?" : "") + """
                 ORDER BY (o.status NOT IN ('PAID', 'CANCELLED')) DESC,
                          CASE WHEN o.status NOT IN ('PAID', 'CANCELLED') THEN o.created_at END,
                          o.created_at DESC
                 LIMIT ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            if (status != null && !open) ps.setString(i++, status);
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
                rs.getString("voucher_code"),
                rs.getBigDecimal("discount"),
                rs.getBigDecimal("shipping_fee"),
                rs.getBigDecimal("final_amount"),
                rs.getObject("created_at", OffsetDateTime.class),
                null,
                rs.getString("cancel_reason"),
                rs.getString("carrier") == null ? null : new Shipment(rs.getString("carrier"),
                        rs.getString("carrier_phone"), rs.getString("tracking_code"), rs.getString("tracking_url")),
                rs.getString("attention"),
                rs.getObject("packed_at", OffsetDateTime.class),
                null,
                null,
                null);
    }
}
