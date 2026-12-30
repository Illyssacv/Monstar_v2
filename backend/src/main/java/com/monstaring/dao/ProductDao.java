package com.monstaring.dao;

import com.monstaring.dto.ProductRequest;
import com.monstaring.model.Product;

import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class ProductDao {

    /** Giá bán lúc này của sản phẩm p. */
    private static final String SELLING_PRICE = "CASE WHEN p.sale_price IS NOT NULL AND (p.sale_ends_on IS NULL"
            + " OR p.sale_ends_on >= CURRENT_DATE) THEN p.sale_price ELSE p.price END";

    private static final String SELECT = "SELECT " + SELLING_PRICE + """
             AS selling_price, p.id, p.category_id, c.name AS category_name, p.name, p.barcode, p.price,
                   p.sale_price, p.sale_ends_on, p.stock_quantity, p.low_stock_at,
                   p.stock_quantity - (SELECT COALESCE(sum(b.remaining), 0) FROM stock_batches b
                                       WHERE b.product_id = p.id AND b.remaining > 0 AND b.expires_on < CURRENT_DATE) AS sellable_quantity,
                   p.unit, p.description, p.image_url, p.version
            FROM products p JOIN categories c ON c.id = p.category_id
            WHERE p.deleted = FALSE
            """;

    /** Tìm kiếm theo tên/barcode (ILIKE = LIKE không phân biệt hoa thường) + lọc danh mục. */
    public List<Product> search(Connection c, String keyword, Integer categoryId) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT);
        List<Object> params = new ArrayList<>();
        if (keyword != null) {
            sql.append(" AND (p.name ILIKE ? OR p.barcode = ?)");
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
    }

    public Optional<Product> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " AND p.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Product> findByBarcode(Connection c, String barcode) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " AND p.barcode = ?")) {
            ps.setString(1, barcode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Tồn kho bắt đầu từ 0, tồn đầu kỳ đi qua Stock để có lô. */
    public int insert(Connection c, ProductRequest r) throws SQLException {
        String sql = """
                INSERT INTO products (category_id, name, barcode, price, stock_quantity, unit, description, image_url,
                                      sale_price, sale_ends_on, low_stock_at)
                VALUES (?, ?, ?, ?, 0, ?, ?, ?, ?, ?, COALESCE(?, 10)) RETURNING id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, r.categoryId());
            ps.setString(2, r.name());
            ps.setString(3, blankToNull(r.barcode()));
            ps.setBigDecimal(4, r.price());
            ps.setString(5, r.unit() == null ? "cái" : r.unit());
            ps.setString(6, r.description());
            ps.setString(7, blankToNull(r.imageUrl()));
            ps.setBigDecimal(8, r.salePrice());
            ps.setObject(9, r.saleEndsOn(), Types.DATE);
            ps.setObject(10, r.lowStockAt(), Types.INTEGER);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /**
     * Sửa thông tin (không sửa tồn kho ở đây – tồn kho đi qua InventoryService).
     * imageUrl null = giữ ảnh cũ (client JavaFX không có ô ảnh), chuỗi rỗng = xóa ảnh.
     * Optimistic lock: chỉ cập nhật khi version khớp; trả về false nếu ai đó vừa sửa trước.
     */
    public boolean update(Connection c, int id, ProductRequest r) throws SQLException {
        String sql = """
                UPDATE products SET category_id = ?, name = ?, barcode = ?, price = ?, unit = ?,
                       description = ?, image_url = NULLIF(COALESCE(?, image_url), ''),
                       sale_price = ?, sale_ends_on = ?,
                       low_stock_at = COALESCE(?, low_stock_at), version = version + 1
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
            ps.setBigDecimal(8, r.salePrice());
            ps.setObject(9, r.saleEndsOn(), Types.DATE);
            ps.setObject(10, r.lowStockAt(), Types.INTEGER);
            ps.setInt(11, id);
            ps.setInt(12, r.version());
            return ps.executeUpdate() == 1;
        }
    }

    public boolean softDelete(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE products SET deleted = TRUE WHERE id = ? AND deleted = FALSE")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    /**
     * Cộng/trừ tồn kho an toàn: điều kiện "stock_quantity + delta >= 0" nằm ngay trong UPDATE,
     * PostgreSQL khóa dòng nên 2 thu ngân bán cùng lúc cũng không thể làm âm kho.
     * Không tăng version: version chỉ canh hai người cùng sửa thông tin, mà form sửa không đụng tới tồn kho.
     * @return giá bán hiện tại nếu thành công, null nếu không đủ hàng / không tồn tại.
     */
    public BigDecimal changeStock(Connection c, int productId, int delta) throws SQLException {
        String sql = """
                UPDATE products p SET stock_quantity = stock_quantity + ?
                WHERE id = ? AND deleted = FALSE AND stock_quantity + ? >= 0
                RETURNING\s""" + SELLING_PRICE;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, delta);
            ps.setInt(2, productId);
            ps.setInt(3, delta);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getBigDecimal(1) : null;
            }
        }
    }

    /** Trả hàng về kho khi hủy đơn, kể cả sản phẩm đã bị ẩn sau khi bán. */
    public void restock(Connection c, int productId, int quantity) throws SQLException {
        String sql = "UPDATE products SET stock_quantity = stock_quantity + ? WHERE id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, quantity);
            ps.setInt(2, productId);
            ps.executeUpdate();
        }
    }

    /** Hàng bán được đã xuống tới mức cảnh báo riêng của từng sản phẩm. */
    public List<Product> findLowStock(Connection c) throws SQLException {
        String sql = "SELECT * FROM (" + SELECT + ") t WHERE sellable_quantity <= low_stock_at ORDER BY sellable_quantity, name";
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<Product> list = new ArrayList<>();
            while (rs.next()) list.add(map(rs));
            return list;
        }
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
                rs.getBigDecimal("sale_price"),
                rs.getObject("sale_ends_on", LocalDate.class),
                rs.getBigDecimal("selling_price"),
                rs.getInt("stock_quantity"),
                rs.getInt("sellable_quantity"),
                rs.getInt("low_stock_at"),
                rs.getString("unit"),
                rs.getString("description"),
                rs.getString("image_url"),
                rs.getInt("version"));
    }
}
