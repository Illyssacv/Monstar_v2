package com.monstaring.dao;

import com.monstaring.model.OrderReturn;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Bảng order_returns và order_return_items. */
@Repository
public class ReturnDao {

    /** {@code lines}: mã sản phẩm → số lượng trả. */
    public void insert(Connection c, int orderId, int employeeId, BigDecimal refund, String method, String reason,
                       Map<Integer, Integer> lines) throws SQLException {
        String sql = """
                INSERT INTO order_returns (order_id, employee_id, refund_amount, refund_method, reason)
                VALUES (?, ?, ?, ?, ?) RETURNING id
                """;
        int id;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            ps.setInt(2, employeeId);
            ps.setBigDecimal(3, refund);
            ps.setString(4, method);
            ps.setString(5, reason);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                id = rs.getInt(1);
            }
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO order_return_items (return_id, product_id, quantity) VALUES (?, ?, ?)")) {
            for (var line : lines.entrySet()) {
                ps.setInt(1, id);
                ps.setInt(2, line.getKey());
                ps.setInt(3, line.getValue());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    public List<OrderReturn> findByOrder(Connection c, int orderId) throws SQLException {
        String sql = """
                SELECT r.id, r.created_at, e.full_name, r.refund_amount, r.refund_method, r.reason,
                       i.product_id, p.name, i.quantity
                FROM order_returns r
                JOIN employees e ON e.id = r.employee_id
                JOIN order_return_items i ON i.return_id = r.id
                JOIN products p ON p.id = i.product_id
                WHERE r.order_id = ? ORDER BY r.id, i.product_id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                List<OrderReturn> list = new ArrayList<>();
                while (rs.next()) {
                    if (list.isEmpty() || list.getLast().id() != rs.getInt(1)) {
                        list.add(new OrderReturn(rs.getInt(1), rs.getObject(2, OffsetDateTime.class), rs.getString(3),
                                rs.getBigDecimal(4), rs.getString(5), rs.getString(6), new ArrayList<>()));
                    }
                    list.getLast().items().add(new OrderReturn.Item(rs.getInt(7), rs.getString(8), rs.getInt(9)));
                }
                return list;
            }
        }
    }
}
