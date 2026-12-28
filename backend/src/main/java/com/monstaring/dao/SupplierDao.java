package com.monstaring.dao;

import com.monstaring.model.Supplier;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class SupplierDao {

    private static final String SELECT = "SELECT id, name, phone, address, note FROM suppliers WHERE deleted = FALSE";

    public List<Supplier> findAll(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " ORDER BY name"); ResultSet rs = ps.executeQuery()) {
            List<Supplier> list = new ArrayList<>();
            while (rs.next()) list.add(map(rs));
            return list;
        }
    }

    public Optional<Supplier> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " AND id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public int insert(Connection c, Supplier s) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO suppliers (name, phone, address, note) VALUES (?, ?, ?, ?) RETURNING id")) {
            setFields(ps, s);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public boolean update(Connection c, int id, Supplier s) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE suppliers SET name = ?, phone = ?, address = ?, note = ? WHERE id = ? AND deleted = FALSE")) {
            setFields(ps, s);
            ps.setInt(5, id);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean softDelete(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE suppliers SET deleted = TRUE WHERE id = ? AND deleted = FALSE")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    private static void setFields(PreparedStatement ps, Supplier s) throws SQLException {
        ps.setString(1, s.name());
        ps.setString(2, s.phone());
        ps.setString(3, s.address());
        ps.setString(4, s.note());
    }

    private static Supplier map(ResultSet rs) throws SQLException {
        return new Supplier(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5));
    }
}
