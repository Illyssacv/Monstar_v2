package com.monstaring.dao;

import com.monstaring.model.Voucher;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class VoucherDao {

    private static final String SELECT = """
            SELECT v.*, (SELECT count(*) FROM orders o WHERE o.voucher_id = v.id AND o.status <> 'CANCELLED') AS used
            FROM vouchers v WHERE v.deleted = FALSE
            """;

    public List<Voucher> findAll(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " ORDER BY v.id DESC"); ResultSet rs = ps.executeQuery()) {
            List<Voucher> list = new ArrayList<>();
            while (rs.next()) list.add(map(rs));
            return list;
        }
    }

    public Optional<Voucher> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " AND v.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Voucher> findByCode(Connection c, String code) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " AND v.code = ?")) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Xếp hàng các đơn cùng dùng một mã tới hết transaction, gọi trước khi đếm lượt để không vượt giới hạn. */
    public void lock(Connection c, String code) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM vouchers WHERE code = ? AND deleted = FALSE FOR UPDATE")) {
            ps.setString(1, code);
            ps.executeQuery();
        }
    }

    public int countUsesBy(Connection c, int voucherId, int customerId) throws SQLException {
        String sql = "SELECT count(*) FROM orders WHERE voucher_id = ? AND customer_id = ? AND status <> 'CANCELLED'";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, voucherId);
            ps.setInt(2, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public int insert(Connection c, Voucher v) throws SQLException {
        String sql = """
                INSERT INTO vouchers (code, name, kind, value, max_discount, min_order, starts_on, ends_on,
                                      max_uses, max_uses_per_customer, active)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            setFields(ps, v);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public void update(Connection c, int id, Voucher v) throws SQLException {
        String sql = """
                UPDATE vouchers SET code = ?, name = ?, kind = ?, value = ?, max_discount = ?, min_order = ?, starts_on = ?,
                       ends_on = ?, max_uses = ?, max_uses_per_customer = ?, active = ?
                WHERE id = ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            setFields(ps, v);
            ps.setInt(12, id);
            ps.executeUpdate();
        }
    }

    public void softDelete(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE vouchers SET deleted = TRUE WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    private static void setFields(PreparedStatement ps, Voucher v) throws SQLException {
        ps.setString(1, v.code());
        ps.setString(2, v.name());
        ps.setString(3, v.kind());
        ps.setBigDecimal(4, v.value());
        ps.setBigDecimal(5, v.maxDiscount());
        ps.setBigDecimal(6, v.minOrder());
        ps.setObject(7, v.startsOn(), Types.DATE);
        ps.setObject(8, v.endsOn(), Types.DATE);
        ps.setObject(9, v.maxUses(), Types.INTEGER);
        ps.setObject(10, v.maxUsesPerCustomer(), Types.INTEGER);
        ps.setBoolean(11, v.active());
    }

    private static Voucher map(ResultSet rs) throws SQLException {
        return new Voucher(rs.getInt("id"), rs.getString("code"), rs.getString("name"), rs.getString("kind"),
                rs.getBigDecimal("value"), rs.getBigDecimal("max_discount"), rs.getBigDecimal("min_order"),
                rs.getObject("starts_on", LocalDate.class), rs.getObject("ends_on", LocalDate.class),
                (Integer) rs.getObject("max_uses"), (Integer) rs.getObject("max_uses_per_customer"),
                rs.getBoolean("active"), rs.getInt("used"));
    }
}
