package com.monstaring.dao;

import com.monstaring.dto.BatchRequest;
import com.monstaring.model.Batch;

import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Bảng stock_batches và order_batches. Mọi hàm đổi số lượng phải gọi sau khi đã đổi products.stock_quantity trong cùng
 * transaction: lúc đó dòng sản phẩm đang bị khóa nên các lô của nó không ai khác sửa được.
 */
@Repository
public class BatchDao {

    static final String RECEIPT_CODE = "'PN' || lpad(b.receipt_id::text, 6, '0')";

    private static final String SELECT = """
            SELECT b.id, b.product_id, p.name AS product_name, p.unit, b.code, b.expires_on, b.unit_cost, b.quantity,
                   b.remaining, %s AS receipt_code, s.name AS supplier_name, b.created_at
            FROM stock_batches b
            JOIN products p ON p.id = b.product_id
            LEFT JOIN stock_receipts r ON r.id = b.receipt_id
            LEFT JOIN suppliers s ON s.id = r.supplier_id
            """.formatted(RECEIPT_CODE);

    private static final String NEAREST_EXPIRY_FIRST = " ORDER BY b.expires_on NULLS LAST, b.id";

    /** Các lô còn hàng, {@code productId} null là mọi sản phẩm. */
    public List<Batch> findInStock(Connection c, Integer productId) throws SQLException {
        String sql = SELECT + " WHERE b.remaining > 0 AND p.deleted = FALSE" + (productId == null ? "" : " AND b.product_id = ?")
                + " ORDER BY p.name, b.expires_on NULLS LAST, b.id";
        return query(c, sql, productId == null ? List.of() : List.of(productId));
    }

    /** Các lô còn hàng đã hết hạn hoặc hết hạn trong {@code days} ngày tới. */
    public List<Batch> findExpiring(Connection c, int days) throws SQLException {
        return query(c, SELECT + " WHERE b.remaining > 0 AND p.deleted = FALSE AND b.expires_on <= CURRENT_DATE + ?" + NEAREST_EXPIRY_FIRST, List.of(days));
    }

    public List<Batch> findByReceipt(Connection c, int receiptId) throws SQLException {
        return query(c, SELECT + " WHERE b.receipt_id = ? ORDER BY b.id", List.of(receiptId));
    }

    public Optional<Batch> findById(Connection c, int id) throws SQLException {
        return query(c, SELECT + " WHERE b.id = ?", List.of(id)).stream().findFirst();
    }

    /** Các lô bán được, gần hết hạn trước. */
    public List<Batch> findSellable(Connection c, int productId) throws SQLException {
        return query(c, SELECT + " WHERE b.remaining > 0 AND b.product_id = ? AND (b.expires_on IS NULL OR b.expires_on >= CURRENT_DATE)"
                + NEAREST_EXPIRY_FIRST, List.of(productId));
    }

    /** Các lô còn hàng kể cả đã hết hạn, gần hết hạn trước. */
    public List<Batch> findRemaining(Connection c, int productId) throws SQLException {
        return query(c, SELECT + " WHERE b.remaining > 0 AND b.product_id = ?" + NEAREST_EXPIRY_FIRST, List.of(productId));
    }

    public void insert(Connection c, int productId, Integer receiptId, String code, LocalDate expiresOn, BigDecimal unitCost, int quantity)
            throws SQLException {
        String sql = "INSERT INTO stock_batches (product_id, receipt_id, code, expires_on, unit_cost, quantity, remaining) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, productId);
            ps.setObject(2, receiptId, Types.INTEGER);
            ps.setString(3, code);
            ps.setObject(4, expiresOn, Types.DATE);
            ps.setBigDecimal(5, unitCost);
            ps.setInt(6, quantity);
            ps.setInt(7, quantity);
            ps.executeUpdate();
        }
    }

    public void update(Connection c, int id, BatchRequest r) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE stock_batches SET code = ?, expires_on = ?, unit_cost = ? WHERE id = ?")) {
            ps.setString(1, r.code());
            ps.setObject(2, r.expiresOn(), Types.DATE);
            ps.setBigDecimal(3, r.unitCost());
            ps.setInt(4, id);
            ps.executeUpdate();
        }
    }

    /** @return false nếu lô không còn đủ số cần trừ */
    public boolean changeRemaining(Connection c, int id, int delta) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE stock_batches SET remaining = remaining + ? WHERE id = ? AND remaining + ? >= 0")) {
            ps.setInt(1, delta);
            ps.setInt(2, id);
            ps.setInt(3, delta);
            return ps.executeUpdate() == 1;
        }
    }

    // ---------- Hóa đơn lấy hàng từ lô nào ----------

    /** Phần của một hóa đơn lấy từ một lô, {@code left} là số khách còn giữ. */
    public record Use(int batchId, int left) {}

    public void insertUse(Connection c, int orderId, Batch b, int quantity) throws SQLException {
        String sql = "INSERT INTO order_batches (order_id, product_id, batch_id, quantity, unit_cost) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            ps.setInt(2, b.productId());
            ps.setInt(3, b.id());
            ps.setInt(4, quantity);
            ps.setBigDecimal(5, b.unitCost());
            ps.executeUpdate();
        }
    }

    /** Hạn dùng xa nhất trước, ngược với thứ tự lúc bán. */
    public List<Use> findUses(Connection c, int orderId, int productId) throws SQLException {
        String sql = """
                SELECT u.batch_id, u.quantity - u.returned FROM order_batches u JOIN stock_batches b ON b.id = u.batch_id
                WHERE u.order_id = ? AND u.product_id = ? AND u.quantity > u.returned
                ORDER BY b.expires_on DESC NULLS FIRST, b.id DESC
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            ps.setInt(2, productId);
            try (ResultSet rs = ps.executeQuery()) {
                List<Use> list = new ArrayList<>();
                while (rs.next()) list.add(new Use(rs.getInt(1), rs.getInt(2)));
                return list;
            }
        }
    }

    public void addReturned(Connection c, int orderId, int productId, int batchId, int quantity) throws SQLException {
        String sql = "UPDATE order_batches SET returned = returned + ? WHERE order_id = ? AND product_id = ? AND batch_id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, quantity);
            ps.setInt(2, orderId);
            ps.setInt(3, productId);
            ps.setInt(4, batchId);
            ps.executeUpdate();
        }
    }

    private static List<Batch> query(Connection c, String sql, List<Object> params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                List<Batch> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new Batch(rs.getInt("id"), rs.getInt("product_id"), rs.getString("product_name"), rs.getString("unit"),
                            rs.getString("code"), rs.getObject("expires_on", LocalDate.class), rs.getBigDecimal("unit_cost"),
                            rs.getInt("quantity"), rs.getInt("remaining"), rs.getString("receipt_code"), rs.getString("supplier_name"),
                            rs.getObject("created_at", OffsetDateTime.class)));
                }
                return list;
            }
        }
    }
}
