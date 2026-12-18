package com.monstaring.infrastructure.persistence;

import com.monstaring.application.port.OrderRepository;

import com.monstaring.domain.model.Order;
import com.monstaring.domain.model.OrderItem;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcOrderRepository implements OrderRepository {

    private final Jdbc jdbc;

    public JdbcOrderRepository(Jdbc jdbc) {
        this.jdbc = jdbc;
    }

    private static final String SELECT = """
            SELECT o.id, o.code, o.customer_id, cu.full_name AS customer_name, o.employee_id,
                   e.full_name AS employee_name, o.total_amount, o.discount, o.final_amount,
                   o.payment_method, o.status, o.note, o.created_at
            FROM orders o
            JOIN employees e ON e.id = o.employee_id
            LEFT JOIN customers cu ON cu.id = o.customer_id
            WHERE o.deleted = FALSE
            """;

    @Override
    public int insertOrder(String code, Integer customerId, int employeeId, BigDecimal total, BigDecimal discount, BigDecimal finalAmount, String paymentMethod, String note) {
        return jdbc.call(c -> {
            String sql = """
                    INSERT INTO orders (code, customer_id, employee_id, total_amount, discount, final_amount,
                                        payment_method, status, note)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'PAID', ?)
                    """;
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, code);
                ps.setObject(2, customerId, Types.INTEGER);
                ps.setInt(3, employeeId);
                ps.setBigDecimal(4, total);
                ps.setBigDecimal(5, discount);
                ps.setBigDecimal(6, finalAmount);
                ps.setString(7, paymentMethod);
                ps.setString(8, note);
                return Jdbc.insertId(ps);
            }
        });
    }

    /** Thêm nhiều dòng chi tiết bằng batch (1 lần gửi xuống DB). */
    @Override
    public void insertItems(int orderId, List<OrderItem> items) {
        jdbc.run(c -> {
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
        });
    }

    @Override
    public List<Order> search(LocalDate from, LocalDate to, String status, String keyword) {
        return jdbc.call(c -> {
            StringBuilder sql = new StringBuilder(SELECT);
            List<Object> params = new ArrayList<>();
            sql.append(" AND DATE(o.created_at) BETWEEN ? AND ?");
            params.add(from);
            params.add(to);
            if (status != null) { sql.append(" AND o.status = ?"); params.add(status); }
            if (keyword != null) {
                sql.append(" AND (o.code LIKE ? OR cu.full_name LIKE ? OR cu.phone LIKE ?)");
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
        });
    }

    @Override
    public Optional<Order> findById(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement(SELECT + " AND o.id = ?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs).withItems(findItems(id))) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<OrderItem> findItems(int orderId) {
        return jdbc.call(c -> {
            String sql = """
                    SELECT d.product_id, p.name, d.quantity, d.unit_price, d.subtotal
                    FROM order_details d JOIN products p ON p.id = d.product_id
                    WHERE d.order_id = ? ORDER BY d.id
                    """;
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, orderId);
                try (ResultSet rs = ps.executeQuery()) {
                    List<OrderItem> list = new ArrayList<>();
                    while (rs.next()) {
                        list.add(new OrderItem(rs.getInt(1), rs.getString(2), rs.getInt(3),
                                rs.getBigDecimal(4), rs.getBigDecimal(5)));
                    }
                    return list;
                }
            }
        });
    }

    @Override
    public boolean updateStatus(int id, String status) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE orders SET status = ? WHERE id = ? AND deleted = FALSE")) {
                ps.setString(1, status);
                ps.setInt(2, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean softDelete(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE orders SET deleted = TRUE WHERE id = ? AND deleted = FALSE")) {
                ps.setInt(1, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    private Order map(ResultSet rs) throws SQLException {
        return new Order(
                rs.getInt("id"),
                rs.getString("code"),
                (Integer) rs.getObject("customer_id"),
                rs.getString("customer_name"),
                rs.getInt("employee_id"),
                rs.getString("employee_name"),
                rs.getBigDecimal("total_amount"),
                rs.getBigDecimal("discount"),
                rs.getBigDecimal("final_amount"),
                rs.getString("payment_method"),
                rs.getString("status"),
                rs.getString("note"),
                rs.getObject("created_at", java.time.OffsetDateTime.class),
                null);
    }
}
