package com.monstaring.infrastructure.persistence;

import com.monstaring.application.port.ProductRepository;

import com.monstaring.application.dto.ProductRequest;
import com.monstaring.domain.model.Product;

import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcProductRepository implements ProductRepository {

    private final Jdbc jdbc;

    public JdbcProductRepository(Jdbc jdbc) {
        this.jdbc = jdbc;
    }

    private static final String SELECT = """
            SELECT p.id, p.category_id, c.name AS category_name, p.name, p.barcode, p.price,
                   p.stock_quantity, p.unit, p.description, p.image_url, p.version
            FROM products p JOIN categories c ON c.id = p.category_id
            WHERE p.deleted = FALSE
            """;

    /** Tìm kiếm theo tên/barcode (LIKE với collation _ci không phân biệt hoa thường) + lọc danh mục. */
    @Override
    public List<Product> search(String keyword, Integer categoryId) {
        return jdbc.call(c -> {
            StringBuilder sql = new StringBuilder(SELECT);
            List<Object> params = new ArrayList<>();
            if (keyword != null) {
                sql.append(" AND (p.name LIKE ? OR p.barcode = ?)");
                params.add("%" + keyword + "%");
                params.add(keyword);
            }
            if (categoryId != null) {
                sql.append(" AND p.category_id = ?");
                params.add(categoryId);
            }
            sql.append(" ORDER BY p.name");
            try (PreparedStatement ps = c.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    List<Product> list = new ArrayList<>();
                    while (rs.next()) list.add(map(rs));
                    return list;
                }
            }
        });
    }

    @Override
    public Optional<Product> findById(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement(SELECT + " AND p.id = ?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public Optional<Product> findByBarcode(String barcode) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement(SELECT + " AND p.barcode = ?")) {
                ps.setString(1, barcode);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public int insert(ProductRequest r) {
        return jdbc.call(c -> {
            String sql = """
                    INSERT INTO products (category_id, name, barcode, price, stock_quantity, unit, description, image_url)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """;
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, r.categoryId());
                ps.setString(2, r.name());
                ps.setString(3, blankToNull(r.barcode()));
                ps.setBigDecimal(4, r.price());
                ps.setInt(5, r.stockQuantity() == null ? 0 : r.stockQuantity());
                ps.setString(6, r.unit() == null ? "cái" : r.unit());
                ps.setString(7, r.description());
                ps.setString(8, r.imageUrl());
                return Jdbc.insertId(ps);
            }
        });
    }

    /**
     * Sửa thông tin (không sửa tồn kho ở đây – tồn kho đi qua InventoryService).
     * Optimistic lock: chỉ cập nhật khi version khớp; trả về false nếu ai đó vừa sửa trước.
     */
    @Override
    public boolean update(int id, ProductRequest r) {
        return jdbc.call(c -> {
            String sql = """
                    UPDATE products SET category_id = ?, name = ?, barcode = ?, price = ?, unit = ?,
                           description = ?, image_url = ?, version = version + 1
                    WHERE id = ? AND version = ? AND deleted = FALSE
                    """;
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, r.categoryId());
                ps.setString(2, r.name());
                ps.setString(3, blankToNull(r.barcode()));
                ps.setBigDecimal(4, r.price());
                ps.setString(5, r.unit() == null ? "cái" : r.unit());
                ps.setString(6, r.description());
                ps.setString(7, r.imageUrl());
                ps.setInt(8, id);
                ps.setInt(9, r.version());
                return ps.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean softDelete(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE products SET deleted = TRUE WHERE id = ? AND deleted = FALSE")) {
                ps.setInt(1, id);
                return ps.executeUpdate() == 1;
            }
        });
    }

    /**
     * Cộng/trừ tồn kho an toàn: điều kiện "stock_quantity + delta >= 0" nằm ngay trong UPDATE,
     * DB khóa dòng nên 2 thu ngân bán cùng lúc cũng không thể làm âm kho.
     * @return giá bán hiện tại nếu thành công, null nếu không đủ hàng / không tồn tại.
     */
    @Override
    public BigDecimal changeStock(int productId, int delta) {
        return jdbc.call(c -> {
            String sql = """
                    UPDATE products SET stock_quantity = stock_quantity + ?, version = version + 1
                    WHERE id = ? AND deleted = FALSE AND stock_quantity + ? >= 0
                    """;
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, delta);
                ps.setInt(2, productId);
                ps.setInt(3, delta);
                if (ps.executeUpdate() == 0) return null;
            }
            // MySQL không có RETURNING: dòng đã bị UPDATE khóa trong transaction nên đọc lại giá vẫn nhất quán
            try (PreparedStatement ps = c.prepareStatement("SELECT price FROM products WHERE id = ?")) {
                ps.setInt(1, productId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getBigDecimal(1) : null;
                }
            }
        });
    }

    @Override
    public List<Product> findLowStock(int threshold) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement(SELECT + " AND p.stock_quantity <= ? ORDER BY p.stock_quantity")) {
                ps.setInt(1, threshold);
                try (ResultSet rs = ps.executeQuery()) {
                    List<Product> list = new ArrayList<>();
                    while (rs.next()) list.add(map(rs));
                    return list;
                }
            }
        });
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private Product map(ResultSet rs) throws SQLException {
        return new Product(
                rs.getInt("id"),
                rs.getInt("category_id"),
                rs.getString("category_name"),
                rs.getString("name"),
                rs.getString("barcode"),
                rs.getBigDecimal("price"),
                rs.getInt("stock_quantity"),
                rs.getString("unit"),
                rs.getString("description"),
                rs.getString("image_url"),
                rs.getInt("version"));
    }
}
