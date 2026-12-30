package com.monstaring.dao;

import com.monstaring.model.Schedule;
import com.monstaring.model.ShiftType;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class ScheduleDao {

    private static final String SELECT = """
            SELECT s.id, s.employee_id, e.full_name, s.shift_type_id, st.name, st.start_time, st.end_time, s.work_date
            FROM schedules s
            JOIN employees e ON e.id = s.employee_id
            JOIN shift_types st ON st.id = s.shift_type_id
            """;

    public List<ShiftType> findShiftTypes(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id, name, start_time, end_time FROM shift_types ORDER BY start_time");
             ResultSet rs = ps.executeQuery()) {
            List<ShiftType> list = new ArrayList<>();
            while (rs.next()) {
                list.add(new ShiftType(rs.getInt(1), rs.getString(2),
                        rs.getObject(3, LocalTime.class), rs.getObject(4, LocalTime.class)));
            }
            return list;
        }
    }

    public List<Schedule> findByRange(Connection c, LocalDate from, LocalDate to, Integer employeeId) throws SQLException {
        String sql = SELECT + " WHERE s.work_date BETWEEN ? AND ?" + (employeeId != null ? " AND s.employee_id = ?" : "") + " ORDER BY s.work_date, st.start_time";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, from);
            ps.setObject(2, to);
            if (employeeId != null) ps.setInt(3, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                List<Schedule> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(map(rs));
                }
                return list;
            }
        }
    }

    public Optional<Schedule> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE s.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    private static Schedule map(ResultSet rs) throws SQLException {
        return new Schedule(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getInt(4), rs.getString(5),
                rs.getObject(6, LocalTime.class), rs.getObject(7, LocalTime.class), rs.getObject(8, LocalDate.class));
    }

    /** Ca từ ngày {@code from} mà người làm được duyệt nghỉ sau khi đã phân ca. */
    private static final String UNCOVERED = """
             JOIN employee_leaves l ON l.employee_id = s.employee_id AND l.status = 'APPROVED' AND s.work_date BETWEEN l.start_date AND l.end_date
                                   AND (l.decided_at IS NULL OR s.created_at < l.decided_at)
            WHERE s.work_date >= ?
            """;

    public List<Schedule> findUncovered(Connection c, LocalDate from) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + UNCOVERED + " ORDER BY s.work_date, st.start_time, s.id")) {
            ps.setObject(1, from);
            try (ResultSet rs = ps.executeQuery()) {
                List<Schedule> list = new ArrayList<>();
                while (rs.next()) list.add(map(rs));
                return list;
            }
        }
    }

    /** Khóa ca nếu nó vẫn đang cần người thay. */
    public Optional<Schedule> lockUncovered(Connection c, int id, LocalDate from) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + UNCOVERED + " AND s.id = ? FOR UPDATE OF s")) {
            ps.setObject(1, from);
            ps.setInt(2, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public void reassign(Connection c, int id, int employeeId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE schedules SET employee_id = ?, created_at = clock_timestamp() WHERE id = ?")) {
            ps.setInt(1, employeeId);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public int insert(Connection c, int employeeId, int shiftTypeId, LocalDate workDate) throws SQLException {
        String sql = "INSERT INTO schedules (employee_id, shift_type_id, work_date, created_at) VALUES (?, ?, ?, clock_timestamp()) RETURNING id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, employeeId);
            ps.setInt(2, shiftTypeId);
            ps.setObject(3, workDate);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public boolean delete(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM schedules WHERE id = ?")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }
}
