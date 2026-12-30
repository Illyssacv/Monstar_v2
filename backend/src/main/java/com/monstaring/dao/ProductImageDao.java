package com.monstaring.dao;

import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Bảng product_images. */
@Repository
public class ProductImageDao {

    public List<Long> findIds(Connection c, int productId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM product_images WHERE product_id = ? ORDER BY position, id")) {
            ps.setInt(1, productId);
            try (ResultSet rs = ps.executeQuery()) {
                List<Long> ids = new ArrayList<>();
                while (rs.next()) ids.add(rs.getLong(1));
                return ids;
            }
        }
    }

    /** Mã các ảnh của mọi sản phẩm có ảnh, theo thứ tự hiện. */
    public Map<Integer, List<Long>> findAllIds(Connection c) throws SQLException {
        String sql = "SELECT product_id, array_agg(id ORDER BY position, id) FROM product_images GROUP BY product_id";
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            Map<Integer, List<Long>> map = new HashMap<>();
            while (rs.next()) map.put(rs.getInt(1), Arrays.asList((Long[]) rs.getArray(2).getArray()));
            return map;
        }
    }

    public Optional<byte[]> findData(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT data FROM product_images WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getBytes(1)) : Optional.empty();
            }
        }
    }

    public void insert(Connection c, int productId, int position, byte[] jpeg) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO product_images (product_id, position, data) VALUES (?, ?, ?)")) {
            ps.setInt(1, productId);
            ps.setInt(2, position);
            ps.setBytes(3, jpeg);
            ps.executeUpdate();
        }
    }

    public boolean delete(Connection c, int productId, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM product_images WHERE id = ? AND product_id = ?")) {
            ps.setLong(1, id);
            ps.setInt(2, productId);
            return ps.executeUpdate() == 1;
        }
    }

    public void setPosition(Connection c, long id, int position) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE product_images SET position = ? WHERE id = ?")) {
            ps.setInt(1, position);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    /** Hai người cùng thêm ảnh cho một sản phẩm thì xếp hàng, để không vượt số ảnh tối đa. */
    public void lockProduct(Connection c, int productId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM products WHERE id = ? FOR NO KEY UPDATE")) {
            ps.setInt(1, productId);
            ps.executeQuery();
        }
    }
}
