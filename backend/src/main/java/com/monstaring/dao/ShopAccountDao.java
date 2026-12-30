package com.monstaring.dao;

import com.monstaring.model.ShopAccount;
import com.monstaring.model.ShopOrderSummary;

import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Bảng shop_accounts, shop_sessions và các đơn gắn với tài khoản. */
@Repository
public class ShopAccountDao {

    /** Đăng nhập lần đầu thì tạo tài khoản. */
    public ShopAccount login(Connection c, String email) throws SQLException {
        String sql = """
                INSERT INTO shop_accounts (email) VALUES (?) ON CONFLICT (email) DO UPDATE SET last_login_at = now()
                RETURNING id, email, full_name, phone, address
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    public void insertSession(Connection c, String tokenHash, long accountId, OffsetDateTime expiresAt) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO shop_sessions (token_hash, account_id, expires_at) VALUES (?, ?, ?)")) {
            ps.setString(1, tokenHash);
            ps.setLong(2, accountId);
            ps.setObject(3, expiresAt);
            ps.executeUpdate();
        }
    }

    public Optional<ShopAccount> findBySession(Connection c, String tokenHash) throws SQLException {
        String sql = """
                SELECT a.id, a.email, a.full_name, a.phone, a.address FROM shop_sessions s JOIN shop_accounts a ON a.id = s.account_id
                WHERE s.token_hash = ? AND s.expires_at > now()
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, tokenHash);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Gia hạn phiên đang dùng, mỗi ngày ghi nhiều nhất một lần. */
    public void extendSession(Connection c, String tokenHash, OffsetDateTime expiresAt) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE shop_sessions SET expires_at = ? WHERE token_hash = ? AND expires_at < ?")) {
            ps.setObject(1, expiresAt);
            ps.setString(2, tokenHash);
            ps.setObject(3, expiresAt.minusDays(1));
            ps.executeUpdate();
        }
    }

    public void deleteSession(Connection c, String tokenHash) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM shop_sessions WHERE token_hash = ?")) {
            ps.setString(1, tokenHash);
            ps.executeUpdate();
        }
    }

    public int deleteExpiredSessions(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM shop_sessions WHERE expires_at <= now()")) {
            return ps.executeUpdate();
        }
    }

    public ShopAccount update(Connection c, long id, String fullName, String phone, String address) throws SQLException {
        String sql = "UPDATE shop_accounts SET full_name = ?, phone = ?, address = ? WHERE id = ? RETURNING id, email, full_name, phone, address";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, fullName);
            ps.setString(2, phone);
            ps.setString(3, address);
            ps.setLong(4, id);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    public void delete(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM shop_accounts WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    /** Gắn các đơn chưa thuộc tài khoản nào. Mã theo dõi là bằng chứng: ai có mã thì vốn đã xem và hủy được đơn. */
    public int claimOrders(Connection c, long accountId, List<String> trackingTokens) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE online_orders SET account_id = ? WHERE tracking_token = ANY(?) AND account_id IS NULL")) {
            ps.setLong(1, accountId);
            ps.setArray(2, c.createArrayOf("varchar", trackingTokens.toArray()));
            return ps.executeUpdate();
        }
    }

    /** Mới nhất trước. */
    public List<ShopOrderSummary> findOrders(Connection c, long accountId, int limit) throws SQLException {
        String sql = """
                SELECT oo.tracking_token, o.code, o.status, o.final_amount, o.created_at,
                       (SELECT count(*) FROM online_order_updates u WHERE u.order_id = o.id) AS updates
                FROM online_orders oo JOIN orders o ON o.id = oo.order_id
                WHERE oo.account_id = ? AND o.deleted = FALSE ORDER BY o.created_at DESC, o.id DESC LIMIT ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, accountId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<ShopOrderSummary> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new ShopOrderSummary(rs.getString("tracking_token"), rs.getString("code"), rs.getString("status"), rs.getInt("updates"),
                            rs.getBigDecimal("final_amount"), rs.getObject("created_at", OffsetDateTime.class)));
                }
                return list;
            }
        }
    }

    /** Sản phẩm tài khoản này đã mua, mua gần đây lên trước, bỏ đơn đã hủy. */
    public List<Integer> findBoughtProducts(Connection c, long accountId, int limit) throws SQLException {
        String sql = """
                SELECT d.product_id FROM online_orders oo
                JOIN orders o ON o.id = oo.order_id AND o.deleted = FALSE AND o.status <> 'CANCELLED'
                JOIN order_details d ON d.order_id = o.id
                WHERE oo.account_id = ? GROUP BY d.product_id ORDER BY max(o.created_at) DESC, d.product_id LIMIT ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, accountId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<Integer> ids = new ArrayList<>();
                while (rs.next()) ids.add(rs.getInt(1));
                return ids;
            }
        }
    }

    private static ShopAccount map(ResultSet rs) throws SQLException {
        return new ShopAccount(rs.getLong("id"), rs.getString("email"), rs.getString("full_name"), rs.getString("phone"), rs.getString("address"));
    }
}
