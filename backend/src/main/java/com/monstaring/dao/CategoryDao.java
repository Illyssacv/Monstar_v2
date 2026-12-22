package com.monstaring.dao;

import com.monstaring.model.Category;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class CategoryDao {

    public List<Category> findAll(Connection c) throws SQLException {
        String sql = "SELECT id, name, description FROM categories WHERE deleted = FALSE ORDER BY name";
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<Category> list = new ArrayList<>();
            while (rs.next()) list.add(map(rs));
            return list;
        }
    }

    public Optional<Category> findById(Connection c, int id) throws SQLException {
        String sql = "SELECT id, name, description FROM categories WHERE id = ? AND deleted = FALSE";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public int insert(Connection c, String name, String description) throws SQLException {
        String sql = "INSERT INTO categories (name, description) VALUES (?, ?) RETURNING id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, description);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public boolean update(Connection c, int id, String name, String description) throws SQLException {
        String sql = "UPDATE categories SET name = ?, description = ? WHERE id = ? AND deleted = FALSE";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, description);
            ps.setInt(3, id);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean softDelete(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE categories SET deleted = TRUE WHERE id = ? AND deleted = FALSE")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    public int countActiveProducts(Connection c, int categoryId) throws SQLException {
        String sql = "SELECT count(*) FROM products WHERE category_id = ? AND deleted = FALSE";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, categoryId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private Category map(ResultSet rs) throws SQLException {
        return new Category(rs.getInt("id"), rs.getString("name"), rs.getString("description"));
    }
}
