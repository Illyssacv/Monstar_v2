package com.monstaring.dao;

import com.monstaring.model.Review;

import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.*;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Bảng product_reviews. */
@Repository
public class ReviewDao {

    private static final String SELECT = """
            SELECT r.id, r.product_id, p.name AS product_name, r.author_name, r.rating, r.comment, r.created_at, o.code, r.hidden
            FROM product_reviews r JOIN products p ON p.id = r.product_id JOIN orders o ON o.id = r.order_id
            """;

    public record Rating(BigDecimal average, int count) {}

    /** Điểm của mọi sản phẩm đã có đánh giá, không tính đánh giá bị ẩn. */
    public Map<Integer, Rating> findRatings(Connection c) throws SQLException {
        String sql = "SELECT product_id, round(avg(rating), 1), count(*) FROM product_reviews WHERE NOT hidden GROUP BY product_id";
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            Map<Integer, Rating> map = new HashMap<>();
            while (rs.next()) map.put(rs.getInt(1), new Rating(rs.getBigDecimal(2), rs.getInt(3)));
            return map;
        }
    }

    public List<Review> findByProduct(Connection c, int productId, int limit) throws SQLException {
        return query(c, SELECT + " WHERE r.product_id = ? AND NOT r.hidden ORDER BY r.id DESC LIMIT ?", productId, limit);
    }

    public List<Review> findByOrder(Connection c, int orderId) throws SQLException {
        return query(c, SELECT + " WHERE r.order_id = ? ORDER BY r.id", orderId);
    }

    public List<Review> findRecent(Connection c, int limit) throws SQLException {
        return query(c, SELECT + " ORDER BY r.id DESC LIMIT ?", limit);
    }

    public Optional<Review> findById(Connection c, long id) throws SQLException {
        return query(c, SELECT + " WHERE r.id = ?", id).stream().findFirst();
    }

    /** Khách sửa lại đánh giá cũ của mình được; đánh giá đã bị ẩn thì vẫn ẩn. */
    public void save(Connection c, int orderId, int productId, String author, int rating, String comment) throws SQLException {
        String sql = """
                INSERT INTO product_reviews (order_id, product_id, author_name, rating, comment) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (order_id, product_id) DO UPDATE SET rating = EXCLUDED.rating, comment = EXCLUDED.comment, created_at = now()
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            ps.setInt(2, productId);
            ps.setString(3, author);
            ps.setInt(4, rating);
            ps.setString(5, comment);
            ps.executeUpdate();
        }
    }

    public void setHidden(Connection c, long id, boolean hidden) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE product_reviews SET hidden = ? WHERE id = ?")) {
            ps.setBoolean(1, hidden);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    private static List<Review> query(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                List<Review> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new Review(rs.getLong("id"), rs.getInt("product_id"), rs.getString("product_name"), rs.getString("author_name"),
                            rs.getInt("rating"), rs.getString("comment"), rs.getObject("created_at", OffsetDateTime.class), rs.getString("code"), rs.getBoolean("hidden")));
                }
                return list;
            }
        }
    }
}
