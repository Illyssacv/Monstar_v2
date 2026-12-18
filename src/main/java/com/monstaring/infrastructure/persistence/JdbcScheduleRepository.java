package com.monstaring.infrastructure.persistence;

import com.monstaring.application.port.ScheduleRepository;

import com.monstaring.domain.model.Schedule;
import com.monstaring.domain.model.ShiftType;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class JdbcScheduleRepository implements ScheduleRepository {

    private final Jdbc jdbc;

    public JdbcScheduleRepository(Jdbc jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ShiftType> findShiftTypes() {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT id, name, start_time, end_time FROM shift_types ORDER BY start_time");
                 ResultSet rs = ps.executeQuery()) {
                List<ShiftType> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new ShiftType(rs.getInt(1), rs.getString(2),
                            rs.getObject(3, LocalTime.class), rs.getObject(4, LocalTime.class)));
                }
                return list;
            }
        });
    }

    @Override
    public List<Schedule> findByRange(LocalDate from, LocalDate to, Integer employeeId) {
        return jdbc.call(c -> {
            String sql = """
                    SELECT s.id, s.employee_id, e.full_name, s.shift_type_id, st.name, st.start_time, st.end_time, s.work_date
                    FROM schedules s
                    JOIN employees e ON e.id = s.employee_id
                    JOIN shift_types st ON st.id = s.shift_type_id
                    WHERE s.work_date BETWEEN ? AND ?
                    """ + (employeeId != null ? " AND s.employee_id = ?" : "") + " ORDER BY s.work_date, st.start_time";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setObject(1, from);
                ps.setObject(2, to);
                if (employeeId != null) ps.setInt(3, employeeId);
                try (ResultSet rs = ps.executeQuery()) {
                    List<Schedule> list = new ArrayList<>();
                    while (rs.next()) {
                        list.add(new Schedule(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getInt(4), rs.getString(5),
                                rs.getObject(6, LocalTime.class), rs.getObject(7, LocalTime.class),
                                rs.getObject(8, LocalDate.class)));
                    }
                    return list;
                }
            }
        });
    }

    @Override
    public int insert(int employeeId, int shiftTypeId, LocalDate workDate) {
        return jdbc.call(c -> {
            String sql = "INSERT INTO schedules (employee_id, shift_type_id, work_date) VALUES (?, ?, ?)";
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, employeeId);
                ps.setInt(2, shiftTypeId);
                ps.setObject(3, workDate);
                return Jdbc.insertId(ps);
            }
        });
    }

    @Override
    public boolean delete(int id) {
        return jdbc.call(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM schedules WHERE id = ?")) {
                ps.setInt(1, id);
                return ps.executeUpdate() == 1;
            }
        });
    }
}
