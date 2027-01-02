package com.monstaring.dao;

import com.monstaring.loyalty.Loyalty;
import com.monstaring.model.Order;
import com.monstaring.model.OrderItem;
import com.monstaring.model.OrderStatus;

import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public class OrderDao {

    private static final String SELECT = """
            SELECT o.id, o.code, o.customer_id, cu.full_name AS customer_name, o.employee_id,
                   e.full_name AS employee_name, o.total_amount, o.discount, o.final_amount,
                   o.final_amount - o.total_amount + o.discount AS shipping_fee,
                   v.code AS voucher_code, o.voucher_discount, o.points_used, o.points_discount, o.point_rate,
                   (SELECT COALESCE(sum(r.refund_amount), 0) FROM order_returns r WHERE r.order_id = o.id) AS refunded_amount,
                   o.payment_method, o.status, o.note, o.created_at, e.username = 'online-shop' AS online
            FROM orders o
            JOIN employees e ON e.id = o.employee_id
            LEFT JOIN customers cu ON cu.id = o.customer_id
            LEFT JOIN vouchers v ON v.id = o.voucher_id
            WHERE o.deleted = FALSE
            """;

    /** Đơn online chưa xong, khớp với {@link OrderStatus#isOpen()}. */
    static final String OPEN_ONLY = " AND o.status IN ('PENDING', 'CONFIRMED', 'SHIPPING')";

    private final ReturnDao returnDao;

    private final AppointmentDao appointmentDao;

    private final Loyalty loyalty;

    public OrderDao(ReturnDao returnDao, AppointmentDao appointmentDao, Loyalty loyalty) {
        this.returnDao = returnDao;
        this.appointmentDao = appointmentDao;
        this.loyalty = loyalty;
    }

    /** Các khoản giảm của một đơn, {@code total} là tổng. */
    public record Discounts(BigDecimal total, Integer voucherId, BigDecimal voucher, int pointsUsed, BigDecimal points) {}

    public int insertOrder(Connection c, String code, Integer customerId, int employeeId, BigDecimal total,
                           Discounts discounts, BigDecimal pointRate, BigDecimal finalAmount, String paymentMethod, String status, String note)
            throws SQLException {
        String sql = """
                INSERT INTO orders (code, customer_id, employee_id, total_amount, discount, final_amount,
                                    payment_method, status, note, voucher_id, voucher_discount, points_used, points_discount, point_rate)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, code);
            ps.setObject(2, customerId, Types.INTEGER);
            ps.setInt(3, employeeId);
            ps.setBigDecimal(4, total);
            ps.setBigDecimal(5, discounts.total());
            ps.setBigDecimal(6, finalAmount);
            ps.setString(7, paymentMethod);
            ps.setString(8, status);
            ps.setString(9, note);
            ps.setObject(10, discounts.voucherId(), Types.INTEGER);
            ps.setBigDecimal(11, discounts.voucher());
            ps.setInt(12, discounts.pointsUsed());
            ps.setBigDecimal(13, discounts.points());
            ps.setBigDecimal(14, pointRate);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Thêm nhiều dòng chi tiết bằng batch (1 lần gửi xuống DB). */
    public void insertItems(Connection c, int orderId, List<OrderItem> items) throws SQLException {
        String sql = "INSERT INTO order_details (order_id, product_id, quantity, unit_price, subtotal) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (OrderItem it : items) {
                ps.setInt(1, orderId);
                ps.setInt(2, it.productId());
                ps.setInt(3, it.quantity());
                ps.setBigDecimal(4, it.unitPrice());
                ps.setBigDecimal(5, it.subtotal());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    public List<Order> search(Connection c, LocalDate from, LocalDate to, String status, String keyword)
            throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT);
        List<Object> params = new ArrayList<>();
        sql.append(" AND o.created_at::date BETWEEN ? AND ?");
        params.add(from);
        params.add(to);
        if (OrderStatus.OPEN.equals(status)) sql.append(OPEN_ONLY);
        else if (status != null) { sql.append(" AND o.status = ?"); params.add(status); }
        if (keyword != null) {
            sql.append(" AND (o.code ILIKE ? OR cu.full_name ILIKE ? OR cu.phone LIKE ?)");
            String k = "%" + keyword + "%";
            params.add(k); params.add(k); params.add(k);
        }
        sql.append(" ORDER BY o.created_at DESC LIMIT 500");
        try (PreparedStatement ps = c.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                List<Order> list = new ArrayList<>();
                while (rs.next()) list.add(map(rs));
                return list;
            }
        }
    }

    /** Mới nhất trước. */
    public List<Order> findByCustomer(Connection c, int customerId, int limit) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " AND o.customer_id = ? ORDER BY o.created_at DESC, o.id DESC LIMIT ?")) {
            ps.setInt(1, customerId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<Order> list = new ArrayList<>();
                while (rs.next()) list.add(map(rs));
                return list;
            }
        }
    }

    /** Ghi hệ số tích điểm lúc đơn online hoàn tất. Gọi cùng transaction với việc đổi sang PAID vì báo cáo lấy ngày theo updated_at. */
    public void setPointRate(Connection c, int id, BigDecimal rate) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE orders SET point_rate = ? WHERE id = ?")) {
            ps.setBigDecimal(1, rate);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public Optional<Order> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " AND o.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs).withDetails(findItems(c, id), returnDao.findByOrder(c, id), appointmentDao.findOrderServices(c, id))) : Optional.empty();
            }
        }
    }

    /** Khóa hóa đơn tới hết transaction, để hai lần trả hàng (hoặc trả hàng và hủy) không chạy cùng lúc. */
    public void lock(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM orders WHERE id = ? FOR UPDATE")) {
            ps.setInt(1, id);
            ps.executeQuery();
        }
    }

    public List<OrderItem> findItems(Connection c, int orderId) throws SQLException {
        String sql = """
                SELECT d.product_id, p.name, d.quantity, d.unit_price, d.subtotal,
                       (SELECT COALESCE(sum(i.quantity), 0) FROM order_return_items i JOIN order_returns r ON r.id = i.return_id
                        WHERE r.order_id = d.order_id AND i.product_id = d.product_id) AS returned
                FROM order_details d JOIN products p ON p.id = d.product_id
                WHERE d.order_id = ? ORDER BY d.id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                List<OrderItem> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new OrderItem(rs.getInt(1), rs.getString(2), rs.getInt(3),
                            rs.getBigDecimal(4), rs.getBigDecimal(5), rs.getInt(6)));
                }
                return list;
            }
        }
    }

    /** Sản phẩm có mặt trong cùng hóa đơn với {@code productId} trong 180 ngày qua, ở quầy và trên web. */
    public List<Integer> findBoughtTogether(Connection c, int productId, int limit) throws SQLException {
        String sql = """
                SELECT other.product_id FROM order_details d
                JOIN orders o ON o.id = d.order_id AND o.status = 'PAID' AND o.deleted = FALSE AND o.created_at > now() - interval '180 days'
                JOIN order_details other ON other.order_id = d.order_id AND other.product_id <> d.product_id
                WHERE d.product_id = ? GROUP BY other.product_id ORDER BY count(*) DESC, other.product_id LIMIT ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, productId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<Integer> ids = new ArrayList<>();
                while (rs.next()) ids.add(rs.getInt(1));
                return ids;
            }
        }
    }

    /** Tối đa 4 món bán nhiều nhất trong 30 ngày qua, đã trừ hàng trả lại. Bán dưới 5 thì chưa coi là bán chạy. */
    public Set<Integer> findBestSellers(Connection c) throws SQLException {
        String sql = """
                SELECT d.product_id FROM order_details d
                JOIN orders o ON o.id = d.order_id
                CROSS JOIN LATERAL (
                    SELECT COALESCE(sum(i.quantity), 0) AS returned
                    FROM order_return_items i JOIN order_returns r ON r.id = i.return_id
                    WHERE r.order_id = d.order_id AND i.product_id = d.product_id) t
                WHERE o.status = 'PAID' AND o.deleted = FALSE AND o.created_at > now() - interval '30 days'
                GROUP BY d.product_id HAVING sum(d.quantity - t.returned) >= 5
                ORDER BY sum(d.quantity - t.returned) DESC, d.product_id LIMIT 4
                """;
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            Set<Integer> ids = new HashSet<>();
            while (rs.next()) ids.add(rs.getInt(1));
            return ids;
        }
    }

    /**
     * Đổi trạng thái chỉ khi đơn vẫn đang ở {@code from}. Trả về false nếu người khác vừa đổi trước
     * (khách hủy đúng lúc nhân viên xác nhận), nhờ vậy không hoàn kho / cộng điểm hai lần.
     */
    public boolean updateStatus(Connection c, int id, String from, String to) throws SQLException {
        String sql = "UPDATE orders SET status = ? WHERE id = ? AND status = ? AND deleted = FALSE";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, to);
            ps.setInt(2, id);
            ps.setString(3, from);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean softDelete(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE orders SET deleted = TRUE WHERE id = ? AND deleted = FALSE")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    private Order map(ResultSet rs) throws SQLException {
        BigDecimal goodsPaid = rs.getBigDecimal("total_amount").subtract(rs.getBigDecimal("discount")).subtract(rs.getBigDecimal("refunded_amount"));
        boolean earning = rs.getObject("customer_id") != null && "PAID".equals(rs.getString("status"));
        return new Order(
                rs.getInt("id"),
                rs.getString("code"),
                (Integer) rs.getObject("customer_id"),
                rs.getString("customer_name"),
                rs.getInt("employee_id"),
                rs.getString("employee_name"),
                rs.getBigDecimal("total_amount"),
                rs.getBigDecimal("discount"),
                rs.getString("voucher_code"),
                rs.getBigDecimal("voucher_discount"),
                rs.getInt("points_used"),
                rs.getBigDecimal("points_discount"),
                rs.getBigDecimal("point_rate"),
                earning ? loyalty.policy().pointsFor(goodsPaid, rs.getBigDecimal("point_rate")) : 0,
                rs.getBigDecimal("shipping_fee"),
                rs.getBigDecimal("final_amount"),
                rs.getBigDecimal("refunded_amount"),
                rs.getString("payment_method"),
                rs.getString("status"),
                rs.getString("note"),
                rs.getObject("created_at", java.time.OffsetDateTime.class),
                rs.getBoolean("online"),
                null, null, null);
    }
}
