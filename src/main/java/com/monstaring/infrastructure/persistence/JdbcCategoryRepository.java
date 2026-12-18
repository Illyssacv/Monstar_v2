package com.monstaring.infrastructure.persistence;

import com.monstaring.application.port.CategoryRepository;

import com.monstaring.domain.model.Category;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcCategoryRepository implements CategoryRepository {

    private final Jdbc jdbc;

    public JdbcCategoryRepository(Jdbc jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Category> findAll() {
        return jdbc.call(c -> {
            String sql = "SELECT id, name, description FROM categories WHERE deleted = FALSE ORDER BY name";
            try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
                List<Category> list = new ArrayList<>();
                while (rs.next()) list.add(map(rs));
                return list;
            }
        });
    }

    @Override
    public Optional<Category> findById(int id) {
        return jdbc.call(c -> {
            String sql = "SELECT id, name, description FROM categories WHERE id = ? AND deleted = FALSE";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public int insert(String name, String description) {
        return jdbc.call(c -> {
            String sql = "INSERT INTO categories (name, description) VALUES (?, ?)";
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, name);
                ps.setString(2, description);
                return Jdbc.insertId(ps);
            }
        });
    }

    @Override
    public boolean update(int id, String name, String description) {
        return jdbc.call(c -> {
            String sql = "UPDATE categories SET name = ?, description = ? WHERE id = ? AND deleted = FALSE";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, name);
                ps.setString(2, description);
                ps.setInt(3, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean softDelete(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE categories SET deleted = TRUE WHERE id = ? AND deleted = FALSE")) {
                ps.setInt(1, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    @Override
    public int countActiveProducts(int categoryId) {
        return jdbc.call(c -> {
            String sql = "SELECT count(*) FROM products WHERE category_id = ? AND deleted = FALSE";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, categoryId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    private Category map(ResultSet rs) throws SQLException {
        return new Category(rs.getInt("id"), rs.getString("name"), rs.getString("description"));
    }
}
