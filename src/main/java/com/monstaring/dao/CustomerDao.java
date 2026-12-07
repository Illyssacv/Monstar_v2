package com.monstaring.dao;

import com.monstaring.model.Customer;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class CustomerDao {

    private static final String SELECT =
            "SELECT id, full_name, phone, email, address, loyalty_points FROM customers WHERE deleted = FALSE";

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

    public void addPoints(Connection c, int id, int points) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE customers SET loyalty_points = GREATEST(loyalty_points + ?, 0) WHERE id = ?")) {
            ps.setInt(1, points);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    private Customer map(ResultSet rs) throws SQLException {
        return new Customer(rs.getInt("id"), rs.getString("full_name"), rs.getString("phone"),
                rs.getString("email"), rs.getString("address"), rs.getInt("loyalty_points"));
    }
}
