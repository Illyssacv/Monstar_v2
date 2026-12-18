package com.monstaring.infrastructure.persistence;

import com.monstaring.application.port.EmployeeRepository;

import com.monstaring.domain.model.Employee;
import com.monstaring.domain.model.Role;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** JDBC cho bảng employees. Mọi method nhận Connection để Service quyết định transaction. */
public class JdbcEmployeeRepository implements EmployeeRepository {

    private final Jdbc jdbc;

    public JdbcEmployeeRepository(Jdbc jdbc) {
        this.jdbc = jdbc;
    }

    private static final String COLS =
            "id, full_name, username, password_hash, role, phone, email, status, created_at";

    @Override
    public Optional<Employee> findByUsername(String username) {
        return jdbc.call(c -> {
            String sql = "SELECT " + COLS + " FROM employees WHERE username = ?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public Optional<Employee> findById(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT " + COLS + " FROM employees WHERE id = ?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public Optional<Employee> findByBarcodeHash(String hash) {
        return jdbc.call(c -> {
            String sql = "SELECT " + COLS + " FROM employees WHERE barcode_hash = ? AND status = 'ACTIVE'";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, hash);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<Employee> findAll(String keyword, boolean includeInactive) {
        return jdbc.call(c -> {
            StringBuilder sql = new StringBuilder("SELECT " + COLS + " FROM employees WHERE 1=1");
            List<Object> params = new ArrayList<>();
            if (!includeInactive) sql.append(" AND status = 'ACTIVE'");
            if (keyword != null) {
                sql.append(" AND (full_name LIKE ? OR username LIKE ? OR phone LIKE ?)");
                String k = "%" + keyword + "%";
                params.add(k); params.add(k); params.add(k);
            }
            sql.append(" ORDER BY id");
            try (PreparedStatement ps = c.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    List<Employee> list = new ArrayList<>();
                    while (rs.next()) list.add(map(rs));
                    return list;
                }
            }
        });
    }

    @Override
    public int insert(String fullName, String username, String passwordHash, Role role, String phone, String email, String barcodeHash) {
        return jdbc.call(c -> {
            String sql = """
                    INSERT INTO employees (full_name, username, password_hash, role, phone, email, barcode_hash)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """;
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, fullName);
                ps.setString(2, username);
                ps.setString(3, passwordHash);
                ps.setString(4, role.name());
                ps.setString(5, phone);
                ps.setString(6, email);
                ps.setString(7, barcodeHash);
                return Jdbc.insertId(ps);
            }
        });
    }

    /** passwordHash / barcodeHash = null nghĩa là giữ nguyên. */
    @Override
    public boolean update(int id, String fullName, Role role, String phone, String email, String status, String passwordHash, String barcodeHash) {
        return jdbc.call(c -> {
            String sql = """
                    UPDATE employees SET full_name = ?, role = ?, phone = ?, email = ?, status = ?,
                           password_hash = COALESCE(?, password_hash),
                           barcode_hash  = COALESCE(?, barcode_hash)
                    WHERE id = ?
                    """;
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, fullName);
                ps.setString(2, role.name());
                ps.setString(3, phone);
                ps.setString(4, email);
                ps.setString(5, status);
                ps.setString(6, passwordHash);
                ps.setString(7, barcodeHash);
                ps.setInt(8, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    /** "Xóa" nhân viên = chuyển INACTIVE (giữ lịch sử hóa đơn, chấm công). */
    @Override
    public boolean deactivate(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE employees SET status = 'INACTIVE' WHERE id = ?")) {
                ps.setInt(1, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    private Employee map(ResultSet rs) throws SQLException {
        return new Employee(
                rs.getInt("id"),
                rs.getString("full_name"),
                rs.getString("username"),
                rs.getString("password_hash"),
                Role.valueOf(rs.getString("role")),
                rs.getString("phone"),
                rs.getString("email"),
                rs.getString("status"),
                rs.getObject("created_at", java.time.OffsetDateTime.class));
    }
}
