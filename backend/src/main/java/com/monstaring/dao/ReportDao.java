package com.monstaring.dao;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Truy vấn thống kê cho UC Sales Report & Analytics. Chỉ tính hóa đơn PAID, theo ngày thu tiền.
 * Ngày thu tiền là updated_at: đơn online được sửa lần cuối đúng lúc chuyển sang PAID, hóa đơn POS thì PAID
 * ngay khi tạo. Nếu sau này cho sửa hóa đơn đã PAID thì cần thêm cột paid_at riêng.
 * Hàng khách trả lại được trừ vào ngày bán của hóa đơn đó, giống như khi hủy cả hóa đơn.
 */
@Repository
public class ReportDao {

    private static final String PAID_IN_RANGE =
            " o.status = 'PAID' AND o.deleted = FALSE AND o.updated_at::date BETWEEN ? AND ? ";

    /** Tiền thực thu của hóa đơn o sau khi trừ phần đã hoàn. */
    private static final String NET =
            "(o.final_amount - (SELECT COALESCE(sum(r.refund_amount), 0) FROM order_returns r WHERE r.order_id = o.id))";

    public Map<String, Object> summary(Connection c, LocalDate from, LocalDate to) throws SQLException {
        String sql = "SELECT count(*), COALESCE(sum(" + NET + "), 0), COALESCE(avg(" + NET + "), 0) FROM orders o WHERE" + PAID_IN_RANGE;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, from);
            ps.setObject(2, to);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("orderCount", rs.getInt(1));
                m.put("revenue", rs.getBigDecimal(2));
                m.put("averageOrder", rs.getBigDecimal(3).setScale(0, java.math.RoundingMode.HALF_UP));
                return m;
            }
        }
    }

    public List<Map<String, Object>> revenueByDay(Connection c, LocalDate from, LocalDate to) throws SQLException {
        String sql = "SELECT o.updated_at::date AS day, count(*), sum(" + NET + ") FROM orders o WHERE"
                + PAID_IN_RANGE + " GROUP BY day ORDER BY day";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, from);
            ps.setObject(2, to);
            try (ResultSet rs = ps.executeQuery()) {
                List<Map<String, Object>> list = new ArrayList<>();
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("date", rs.getObject(1, LocalDate.class));
                    m.put("orderCount", rs.getInt(2));
                    m.put("revenue", rs.getBigDecimal(3));
                    list.add(m);
                }
                return list;
            }
        }
    }

    public List<Map<String, Object>> topProducts(Connection c, LocalDate from, LocalDate to, int limit) throws SQLException {
        String sql = """
                SELECT p.id, p.name, sum(d.quantity - t.returned) AS qty, sum((d.quantity - t.returned) * d.unit_price) AS revenue
                FROM order_details d
                JOIN orders o ON o.id = d.order_id
                JOIN products p ON p.id = d.product_id
                CROSS JOIN LATERAL (
                    SELECT COALESCE(sum(i.quantity), 0) AS returned
                    FROM order_return_items i JOIN order_returns r ON r.id = i.return_id
                    WHERE r.order_id = d.order_id AND i.product_id = d.product_id) t
                WHERE""" + PAID_IN_RANGE + " AND d.quantity > t.returned GROUP BY p.id, p.name ORDER BY qty DESC LIMIT ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, from);
            ps.setObject(2, to);
            ps.setInt(3, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<Map<String, Object>> list = new ArrayList<>();
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("productId", rs.getInt(1));
                    m.put("name", rs.getString(2));
                    m.put("quantity", rs.getInt(3));
                    m.put("revenue", rs.getBigDecimal(4));
                    list.add(m);
                }
                return list;
            }
        }
    }
}
