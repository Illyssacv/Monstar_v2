package com.monstaring.dao;

import com.monstaring.model.PackingOrder;
import com.monstaring.model.PackingOrder.Item;

import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Các đơn online đã xác nhận mà chưa giao, nhìn từ phía đóng gói. */
@Repository
public class PackingDao {

    /** Đơn chưa gói lên trước, xác nhận sớm thì gói trước. */
    public List<PackingOrder> find(Connection c) throws SQLException {
        String sql = """
                SELECT o.id, o.code, h.created_at AS confirmed_at, oo.packed_at, e.full_name AS packed_by,
                       p.id AS product_id, p.name, p.barcode, p.unit, p.image_url, d.quantity,
                       (SELECT i.id FROM product_images i WHERE i.product_id = p.id ORDER BY i.position, i.id LIMIT 1) AS image_id
                FROM online_orders oo
                JOIN orders o ON o.id = oo.order_id
                JOIN order_details d ON d.order_id = o.id
                JOIN products p ON p.id = d.product_id
                LEFT JOIN online_order_history h ON h.order_id = o.id AND h.status = 'CONFIRMED'
                LEFT JOIN employees e ON e.id = oo.packed_by
                WHERE o.status = 'CONFIRMED' AND o.deleted = FALSE
                ORDER BY (oo.packed_at IS NOT NULL), h.created_at, o.id, d.id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            Map<Integer, PackingOrder> orders = new LinkedHashMap<>();
            while (rs.next()) {
                int id = rs.getInt("id");
                PackingOrder order = orders.get(id);
                if (order == null) {
                    order = new PackingOrder(id, rs.getString("code"), rs.getObject("confirmed_at", OffsetDateTime.class),
                            rs.getObject("packed_at", OffsetDateTime.class), rs.getString("packed_by"), new ArrayList<>());
                    orders.put(id, order);
                }
                order.items().add(new Item(rs.getInt("product_id"), rs.getString("name"), rs.getString("barcode"), rs.getString("unit"),
                        rs.getObject("image_id") == null ? rs.getString("image_url") : "/api/shop/images/" + rs.getLong("image_id"), rs.getInt("quantity")));
            }
            return List.copyOf(orders.values());
        }
    }

    public boolean isPacked(Connection c, int orderId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM online_orders WHERE order_id = ? AND packed_at IS NOT NULL")) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** @param employeeId người gói, null là bỏ đánh dấu */
    public void setPacked(Connection c, int orderId, Integer employeeId) throws SQLException {
        String sql = employeeId == null ? "UPDATE online_orders SET packed_at = NULL, packed_by = NULL WHERE order_id = ?"
                : "UPDATE online_orders SET packed_at = now(), packed_by = ? WHERE order_id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            if (employeeId != null) ps.setInt(i++, employeeId);
            ps.setInt(i, orderId);
            ps.executeUpdate();
        }
    }
}
