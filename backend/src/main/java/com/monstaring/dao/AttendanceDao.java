package com.monstaring.dao;

import com.monstaring.model.Attendance;
import com.monstaring.model.Employee;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository
public class AttendanceDao {

    private static final String SELECT = """
            SELECT a.id, a.employee_id, e.full_name, a.work_date, a.check_in, a.check_out, a.edit_reason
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

    public Optional<Attendance> findByDate(Connection c, int employeeId, LocalDate date) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE a.employee_id = ? AND a.work_date = ? FOR UPDATE OF a")) {
            ps.setInt(1, employeeId);
            ps.setObject(2, date);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Quản lý ghi tay hoặc sửa giờ của một ngày. */
    public int save(Connection c, int employeeId, LocalDate date, OffsetDateTime in, OffsetDateTime out, int managerId, String reason) throws SQLException {
        String sql = """
                INSERT INTO attendance (employee_id, work_date, check_in, check_out, edited_by, edit_reason) VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (employee_id, work_date) DO UPDATE SET check_in = EXCLUDED.check_in, check_out = EXCLUDED.check_out,
                       edited_by = EXCLUDED.edited_by, edit_reason = EXCLUDED.edit_reason
                RETURNING id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, employeeId);
            ps.setObject(2, date);
            ps.setObject(3, in);
            ps.setObject(4, out, Types.TIMESTAMP_WITH_TIMEZONE);
            ps.setInt(5, managerId);
            ps.setString(6, reason);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public record EmployeeToday(Employee employee, OffsetDateTime checkIn, OffsetDateTime checkOut) {}

    public List<EmployeeToday> findStaffToday(Connection c) throws SQLException {
        String columns = Arrays.stream(EmployeeDao.COLS.split(", ")).map(x -> "e." + x).collect(Collectors.joining(", "));
        String sql = "SELECT " + columns + """
                , a.check_in, a.check_out FROM employees e
                LEFT JOIN attendance a ON a.employee_id = e.id AND a.work_date = CURRENT_DATE
                WHERE e.status = 'ACTIVE' AND e.username <> 'online-shop' ORDER BY e.full_name, e.id
                """;
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<EmployeeToday> list = new ArrayList<>();
            while (rs.next()) {
                list.add(new EmployeeToday(EmployeeDao.map(rs), rs.getObject("check_in", OffsetDateTime.class), rs.getObject("check_out", OffsetDateTime.class)));
            }
            return list;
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
                rs.getObject(5, OffsetDateTime.class),
                rs.getObject(6, OffsetDateTime.class), rs.getString(7));
    }
}
