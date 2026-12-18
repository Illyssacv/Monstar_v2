package com.monstaring.infrastructure.persistence;

import com.monstaring.application.port.AttendanceRepository;

import com.monstaring.domain.model.Attendance;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcAttendanceRepository implements AttendanceRepository {

    private final Jdbc jdbc;

    public JdbcAttendanceRepository(Jdbc jdbc) {
        this.jdbc = jdbc;
    }

    private static final String SELECT = """
            SELECT a.id, a.employee_id, e.full_name, a.work_date, a.check_in, a.check_out
            FROM attendance a JOIN employees e ON e.id = a.employee_id
            """;

    @Override
    public Optional<Attendance> findToday(int employeeId) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE a.employee_id = ? AND a.work_date = CURRENT_DATE FOR UPDATE")) {
                ps.setInt(1, employeeId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public int checkIn(int employeeId) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO attendance (employee_id, work_date) VALUES (?, CURDATE())", Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, employeeId);
                return Jdbc.insertId(ps);
            }
        });
    }

    @Override
    public void checkOut(int attendanceId) {
        jdbc.run(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE attendance SET check_out = now() WHERE id = ?")) {
                ps.setInt(1, attendanceId);
                ps.executeUpdate();
            }
        });
    }

    @Override
    public Optional<Attendance> findById(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE a.id = ?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<Attendance> findByRange(LocalDate from, LocalDate to, Integer employeeId) {
        return jdbc.call(c -> {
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
        });
    }

    private Attendance map(ResultSet rs) throws SQLException {
        return new Attendance(rs.getInt(1), rs.getInt(2), rs.getString(3),
                rs.getObject(4, LocalDate.class),
                rs.getObject(5, java.time.OffsetDateTime.class),
                rs.getObject(6, java.time.OffsetDateTime.class));
    }
}
