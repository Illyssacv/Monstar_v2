package com.monstaring.infrastructure.persistence;

import com.monstaring.application.port.CustomerRepository;

import com.monstaring.domain.model.Customer;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcCustomerRepository implements CustomerRepository {

    private final Jdbc jdbc;

    public JdbcCustomerRepository(Jdbc jdbc) {
        this.jdbc = jdbc;
    }

    private static final String SELECT =
            "SELECT id, full_name, phone, email, address, loyalty_points FROM customers WHERE deleted = FALSE";

    @Override
    public List<Customer> search(String keyword) {
        return jdbc.call(c -> {
            String sql = SELECT + (keyword != null ? " AND (full_name LIKE ? OR phone LIKE ?)" : "") + " ORDER BY full_name";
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
        });
    }

    @Override
    public Optional<Customer> findById(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement(SELECT + " AND id = ?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public int insert(Customer cu) {
        return jdbc.call(c -> {
            String sql = "INSERT INTO customers (full_name, phone, email, address) VALUES (?, ?, ?, ?)";
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, cu.fullName());
                ps.setString(2, cu.phone());
                ps.setString(3, cu.email());
                ps.setString(4, cu.address());
                return Jdbc.insertId(ps);
            }
        });
    }

    @Override
    public boolean update(int id, Customer cu) {
        return jdbc.call(c -> {
            String sql = "UPDATE customers SET full_name = ?, phone = ?, email = ?, address = ? WHERE id = ? AND deleted = FALSE";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, cu.fullName());
                ps.setString(2, cu.phone());
                ps.setString(3, cu.email());
                ps.setString(4, cu.address());
                ps.setInt(5, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean softDelete(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE customers SET deleted = TRUE WHERE id = ? AND deleted = FALSE")) {
                ps.setInt(1, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    @Override
    public void addPoints(int id, int points) {
        jdbc.run(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE customers SET loyalty_points = GREATEST(loyalty_points + ?, 0) WHERE id = ?")) {
                ps.setInt(1, points);
                ps.setInt(2, id);
                ps.executeUpdate();
            }
        });
    }

    private Customer map(ResultSet rs) throws SQLException {
        return new Customer(rs.getInt("id"), rs.getString("full_name"), rs.getString("phone"),
                rs.getString("email"), rs.getString("address"), rs.getInt("loyalty_points"));
    }
}
