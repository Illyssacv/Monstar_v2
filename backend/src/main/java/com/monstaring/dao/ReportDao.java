package com.monstaring.dao;

import com.monstaring.model.ProfitReport;
import com.monstaring.model.ProfitReport.Totals;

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

    /** Dịch vụ thú cưng đã thu tiền, nhiều tiền nhất trước. Giảm giá của hóa đơn chia theo giá trị giống như với hàng. */
    public List<Map<String, Object>> services(Connection c, LocalDate from, LocalDate to) throws SQLException {
        String sql = """
                WITH paid AS (
                    SELECT o.id, o.total_amount - (SELECT COALESCE(sum(i.quantity * d.unit_price), 0) FROM order_returns r JOIN order_return_items i ON i.return_id = r.id
                                                   JOIN order_details d ON d.order_id = r.order_id AND d.product_id = i.product_id WHERE r.order_id = o.id) AS gross,
                           o.total_amount - o.discount - (SELECT COALESCE(sum(r.refund_amount), 0) FROM order_returns r WHERE r.order_id = o.id) AS net
                    FROM orders o WHERE""" + PAID_IN_RANGE + """
                )
                SELECT s.id, s.name, sum(x.quantity), round(sum(COALESCE(x.subtotal * p.net / NULLIF(p.gross, 0), 0))) AS revenue
                FROM paid p JOIN order_services x ON x.order_id = p.id JOIN services s ON s.id = x.service_id
                GROUP BY s.id, s.name ORDER BY revenue DESC, s.name
                """;
        return Sql.query(c, sql, rs -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("serviceId", rs.getInt(1));
            m.put("name", rs.getString(2));
            m.put("quantity", rs.getInt(3));
            m.put("revenue", rs.getBigDecimal(4));
            return m;
        }, from, to);
    }

    /**
     * Mỗi dòng hàng đã bán (trừ phần trả lại) với tiền thực thu và giá vốn. Giảm giá và tiền hoàn của hóa đơn được chia theo
     * giá trị hàng và dịch vụ, nên cộng các dòng cùng phần dịch vụ ({@link #services}) lại đúng bằng tiền hàng khách đã trả. known: số món rõ giá nhập.
     */
    private static final String SOLD = """
            WITH line AS (
                SELECT o.updated_at::date AS day, d.product_id, d.quantity - t.returned AS qty,
                       (d.quantity - t.returned) * d.unit_price AS gross,
                       sum((d.quantity - t.returned) * d.unit_price) OVER (PARTITION BY o.id)
                           + (SELECT COALESCE(sum(x.subtotal), 0) FROM order_services x WHERE x.order_id = o.id) AS order_gross,
                       o.total_amount - o.discount
                           - (SELECT COALESCE(sum(r.refund_amount), 0) FROM order_returns r WHERE r.order_id = o.id) AS order_net,
                       b.known, b.cost
                FROM orders o
                JOIN order_details d ON d.order_id = o.id
                CROSS JOIN LATERAL (
                    SELECT COALESCE(sum(i.quantity), 0) AS returned
                    FROM order_return_items i JOIN order_returns r ON r.id = i.return_id
                    WHERE r.order_id = d.order_id AND i.product_id = d.product_id) t
                CROSS JOIN LATERAL (
                    SELECT COALESCE(sum(u.quantity - u.returned) FILTER (WHERE u.unit_cost IS NOT NULL), 0) AS known,
                           COALESCE(sum((u.quantity - u.returned) * u.unit_cost), 0) AS cost
                    FROM order_batches u WHERE u.order_id = d.order_id AND u.product_id = d.product_id) b
                WHERE""" + PAID_IN_RANGE + """
            ), sold AS (
                SELECT day, product_id, qty, known, cost, COALESCE(gross * order_net / NULLIF(order_gross, 0), 0) AS revenue
                FROM line WHERE qty > 0
            )
            """;

    private static final String TOTALS = """
            COALESCE(sum(qty), 0) AS quantity, COALESCE(round(sum(revenue)), 0) AS revenue, COALESCE(sum(cost), 0) AS cost,
            COALESCE(round(sum(revenue * known / qty) - sum(cost)), 0) AS profit, COALESCE(sum(qty - known), 0) AS unknown
            """;

    @FunctionalInterface
    private interface Row<T> {
        T map(ResultSet rs) throws SQLException;
    }

    public Totals profit(Connection c, LocalDate from, LocalDate to) throws SQLException {
        return sold(c, "SELECT " + TOTALS + " FROM sold", from, to, ReportDao::totals).getFirst();
    }

    public List<ProfitReport.Day> profitByDay(Connection c, LocalDate from, LocalDate to) throws SQLException {
        return sold(c, "SELECT day, " + TOTALS + " FROM sold GROUP BY day ORDER BY day", from, to,
                rs -> new ProfitReport.Day(rs.getObject("day", LocalDate.class), totals(rs)));
    }

    /** Lãi nhiều nhất trước. */
    public List<ProfitReport.Item> profitByProduct(Connection c, LocalDate from, LocalDate to) throws SQLException {
        return sold(c, "SELECT p.id, p.name, " + TOTALS + " FROM sold JOIN products p ON p.id = sold.product_id"
                + " GROUP BY p.id, p.name ORDER BY profit DESC, p.name", from, to,
                rs -> new ProfitReport.Item(rs.getInt("id"), rs.getString("name"), totals(rs)));
    }

    private static <T> List<T> sold(Connection c, String select, LocalDate from, LocalDate to, Row<T> row) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SOLD + select)) {
            ps.setObject(1, from);
            ps.setObject(2, to);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> list = new ArrayList<>();
                while (rs.next()) list.add(row.map(rs));
                return list;
            }
        }
    }

    private static Totals totals(ResultSet rs) throws SQLException {
        return new Totals(rs.getInt("quantity"), rs.getBigDecimal("revenue"), rs.getBigDecimal("cost"), rs.getBigDecimal("profit"), rs.getInt("unknown"));
    }
}
