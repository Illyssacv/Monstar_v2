package com.monstaring.dao;

import com.monstaring.model.Employee;
import com.monstaring.model.Role;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** JDBC cho bảng employees. Mọi method nhận Connection để Service quyết định transaction. */
@Repository
public class EmployeeDao {

    private static final String COLS =
            "id, full_name, username, password_hash, role, phone, email, status, must_change_password, created_at";

    public Optional<Employee> findByUsername(Connection c, String username) throws SQLException {
        String sql = "SELECT " + COLS + " FROM employees WHERE username = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Employee> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT " + COLS + " FROM employees WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Employee> findByBarcodeHash(Connection c, String hash) throws SQLException {
        String sql = "SELECT " + COLS + " FROM employees WHERE barcode_hash = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, hash);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public List<Employee> findAll(Connection c, String keyword, boolean includeInactive) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT " + COLS + " FROM employees WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (!includeInactive) sql.append(" AND status = 'ACTIVE'");
        if (keyword != null) {
            sql.append(" AND (full_name ILIKE ? OR username ILIKE ? OR phone ILIKE ?)");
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
    }

    /** Mật khẩu do quản lý đặt nên nhân viên phải tự đổi ở lần đăng nhập đầu. */
    public int insert(Connection c, String fullName, String username, String passwordHash, Role role,
                      String phone, String email, String barcodeHash) throws SQLException {
        String sql = """
                INSERT INTO employees (full_name, username, password_hash, role, phone, email, barcode_hash, must_change_password)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE) RETURNING id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, fullName);
            ps.setString(2, username);
            ps.setString(3, passwordHash);
            ps.setString(4, role.name());
            ps.setString(5, phone);
            ps.setString(6, email);
            ps.setString(7, barcodeHash);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** passwordHash / barcodeHash = null nghĩa là giữ nguyên. {@code temporary}: mật khẩu tạm, phải đổi khi đăng nhập. */
    public boolean update(Connection c, int id, String fullName, Role role, String phone, String email,
                          String status, String passwordHash, boolean temporary, String barcodeHash) throws SQLException {
        String sql = """
                UPDATE employees SET full_name = ?, role = ?, phone = ?, email = ?, status = ?,
                       password_hash = COALESCE(?, password_hash),
                       must_change_password = CASE WHEN ? THEN ? ELSE must_change_password END,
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
            ps.setBoolean(7, passwordHash != null);
            ps.setBoolean(8, temporary);
            ps.setString(9, barcodeHash);
            ps.setInt(10, id);
            return ps.executeUpdate() == 1;
        }
    }

    /** Người dùng tự đổi mật khẩu, nên không còn là mật khẩu tạm. */
    public void updatePassword(Connection c, int id, String passwordHash) throws SQLException {
        String sql = "UPDATE employees SET password_hash = ?, must_change_password = FALSE WHERE id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, passwordHash);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    /** "Xóa" nhân viên = chuyển INACTIVE (giữ lịch sử hóa đơn, chấm công). */
    public boolean deactivate(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE employees SET status = 'INACTIVE' WHERE id = ?")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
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
                rs.getBoolean("must_change_password"),
                rs.getObject("created_at", java.time.OffsetDateTime.class));
    }
}
