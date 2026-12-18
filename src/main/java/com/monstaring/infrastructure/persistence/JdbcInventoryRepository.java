package com.monstaring.infrastructure.persistence;

import com.monstaring.application.port.InventoryRepository;

import com.monstaring.domain.model.InventoryTransaction;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class JdbcInventoryRepository implements InventoryRepository {

    private final Jdbc jdbc;

    public JdbcInventoryRepository(Jdbc jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(int productId, int employeeId, String type, int quantity, String note) {
        jdbc.run(c -> {
            String sql = "INSERT INTO inventory_transactions (product_id, employee_id, type, quantity, note) VALUES (?, ?, ?, ?, ?)";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, productId);
                ps.setInt(2, employeeId);
                ps.setString(3, type);
                ps.setInt(4, quantity);
                ps.setString(5, note);
                ps.executeUpdate();
            }
        });
    }

    @Override
    public List<InventoryTransaction> findRecent(Integer productId, int limit) {
        return jdbc.call(c -> {
            String sql = """
                    SELECT t.id, t.product_id, p.name AS product_name, t.employee_id, e.full_name AS employee_name,
                           t.type, t.quantity, t.note, t.created_at
                    FROM inventory_transactions t
                    JOIN products p ON p.id = t.product_id
                    JOIN employees e ON e.id = t.employee_id
                    """ + (productId != null ? " WHERE t.product_id = ?" : "") + " ORDER BY t.created_at DESC LIMIT ?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                int i = 1;
                if (productId != null) ps.setInt(i++, productId);
                ps.setInt(i, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    List<InventoryTransaction> list = new ArrayList<>();
                    while (rs.next()) {
                        list.add(new InventoryTransaction(rs.getInt("id"), rs.getInt("product_id"),
                                rs.getString("product_name"), rs.getInt("employee_id"), rs.getString("employee_name"),
                                rs.getString("type"), rs.getInt("quantity"), rs.getString("note"),
                                rs.getObject("created_at", java.time.OffsetDateTime.class)));
                    }
                    return list;
                }
            }
        });
    }
}
