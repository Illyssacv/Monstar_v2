package com.monstaring.dao;

import com.monstaring.model.Attendance;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class AttendanceDao {

    private static final String SELECT = """
            SELECT a.id, a.employee_id, e.full_name, a.work_date, a.check_in, a.check_out
            FROM attendance a JOIN employees e ON e.id = a.employee_id
            """;

    public Optional<Attendance> findToday(Connection c, int employeeId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE a.employee_id = ? AND a.work_date = CURRENT_DATE FOR UPDATE OF a")) {
            ps.setInt(1, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public int checkIn(Connection c, int employeeId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO attendance (employee_id) VALUES (?) RETURNING id")) {
            ps.setInt(1, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public void checkOut(Connection c, int attendanceId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE attendance SET check_out = now() WHERE id = ?")) {
            ps.setInt(1, attendanceId);
            ps.executeUpdate();
        }
    }

    public Optional<Attendance> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE a.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public List<Attendance> findByRange(Connection c, LocalDate from, LocalDate to, Integer employeeId) throws SQLException {
        String sql = SELECT + " WHERE a.work_date BETWEEN ? AND ?"
                + (employeeId != null ? " AND a.employee_id = ?" : "") + " ORDER BY a.work_date DESC, e.full_name";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, from);
            ps.setObject(2, to);
            if (employeeId != null) ps.setInt(3, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                List<Attendance> list = new ArrayList<>();
                while (rs.next()) list.add(map(rs));
                return list;
            }
        }
    }

    private Attendance map(ResultSet rs) throws SQLException {
        return new Attendance(rs.getInt(1), rs.getInt(2), rs.getString(3),
                rs.getObject(4, LocalDate.class),
                rs.getObject(5, java.time.OffsetDateTime.class),
                rs.getObject(6, java.time.OffsetDateTime.class));
    }
}
