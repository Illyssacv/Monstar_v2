package com.monstaring.dao;

import com.monstaring.model.Appointment;
import com.monstaring.model.ServiceLine;

import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Bảng appointments, appointment_services và order_services. */
@Repository
public class AppointmentDao {

    private static final String SELECT = """
            SELECT a.id, a.pet_id, p.name AS pet_name, p.species, p.breed, p.weight_kg, p.allergies, p.staff_note, p.customer_id,
                   COALESCE(cu.full_name, ac.full_name) AS owner_name, COALESCE(cu.phone, ac.phone) AS owner_phone,
                   a.employee_id, e.full_name AS employee_name, a.room_id, r.name AS room_name, a.starts_at, a.ends_at, a.status, a.online,
                   a.note, a.result_note, a.cancel_reason, o.code AS order_code
            FROM appointments a
            JOIN pets p ON p.id = a.pet_id
            LEFT JOIN customers cu ON cu.id = p.customer_id AND NOT cu.deleted
            LEFT JOIN shop_accounts ac ON ac.id = p.account_id
            LEFT JOIN employees e ON e.id = a.employee_id
            LEFT JOIN hotel_rooms r ON r.id = a.room_id
            LEFT JOIN orders o ON o.id = a.order_id
            WHERE\s""";

    private static final String OPEN = " a.status IN ('PENDING', 'CONFIRMED', 'DOING') ";

    public Optional<Appointment> findById(Connection c, long id) throws SQLException {
        return find(c, "a.id = ?", id).stream().findFirst();
    }

    /** Khóa lịch hẹn tới hết transaction rồi mới đọc, để hai người đổi cùng lúc không ghi đè nhau. */
    public Optional<Appointment> lock(Connection c, long id) throws SQLException {
        Sql.query(c, "SELECT id FROM appointments WHERE id = ? FOR UPDATE", rs -> 1, id);
        return findById(c, id);
    }

    public Optional<Appointment> findByRequest(Connection c, String requestId) throws SQLException {
        return find(c, "a.request_id = ?", requestId).stream().findFirst();
    }

    /** Lịch chưa hủy có giờ nằm trong khoảng. */
    public List<Appointment> findBetween(Connection c, boolean hotel, OffsetDateTime from, OffsetDateTime to) throws SQLException {
        return find(c, "a.status <> 'CANCELLED' AND a." + (hotel ? "room_id" : "employee_id") + " IS NOT NULL AND a.starts_at < ? AND a.ends_at > ? ORDER BY a.starts_at, a.id", to, from);
    }

    public List<Appointment> findForWorker(Connection c, int employeeId, boolean withHotel, OffsetDateTime from, OffsetDateTime to) throws SQLException {
        return find(c, "a.status IN ('CONFIRMED', 'DOING', 'DONE') AND a.starts_at < ? AND a.ends_at > ? AND (a.employee_id = ?" + (withHotel ? " OR a.room_id IS NOT NULL" : "") + ") ORDER BY a.starts_at, a.id", to, from, employeeId);
    }

    /** Lịch còn làm của một nhân viên trong khoảng ngày. */
    public List<Appointment> findOpenOf(Connection c, int employeeId, OffsetDateTime from, OffsetDateTime to) throws SQLException {
        return find(c, OPEN + "AND a.employee_id = ? AND a.starts_at < ? AND a.ends_at > ? ORDER BY a.starts_at", employeeId, to, from);
    }

    public List<Appointment> findByPet(Connection c, long petId, int limit) throws SQLException {
        return find(c, "a.pet_id = ? ORDER BY a.starts_at DESC, a.id DESC LIMIT ?", petId, limit);
    }

    public List<Appointment> findByAccount(Connection c, long accountId, int limit) throws SQLException {
        return find(c, "a.account_id = ? ORDER BY a.starts_at DESC, a.id DESC LIMIT ?", accountId, limit);
    }

    /** Khách đặt trên web, đang chờ cửa hàng xác nhận. Sớm nhất trước. */
    public List<Appointment> findPending(Connection c, int limit) throws SQLException {
        return find(c, "a.status = 'PENDING' ORDER BY a.starts_at, a.id LIMIT ?", limit);
    }

    /** Đã làm xong, chưa tính tiền. */
    public List<Appointment> findUnpaid(Connection c, int limit) throws SQLException {
        return find(c, "a.status = 'DONE' AND a.order_id IS NULL ORDER BY a.updated_at DESC LIMIT ?", limit);
    }

    public boolean accountOwns(Connection c, long id, long accountId) throws SQLException {
        return !Sql.query(c, "SELECT 1 FROM appointments WHERE id = ? AND account_id = ?", rs -> 1, id, accountId).isEmpty();
    }

    public String findAccountEmail(Connection c, long id) throws SQLException {
        return Sql.query(c, "SELECT ac.email FROM appointments a JOIN shop_accounts ac ON ac.id = a.account_id WHERE a.id = ?", rs -> rs.getString(1), id).stream().findFirst().orElse(null);
    }

    public int countOpenByAccount(Connection c, long accountId) throws SQLException {
        return count(c, OPEN + "AND a.account_id = ? AND a.ends_at > now()", accountId);
    }

    public int countOpenByPet(Connection c, long petId) throws SQLException { return count(c, OPEN + "AND a.pet_id = ?", petId); }

    public int countOpenByRoom(Connection c, int roomId) throws SQLException { return count(c, OPEN + "AND a.room_id = ?", roomId); }

    private static int count(Connection c, String where, Object... params) throws SQLException {
        return Sql.query(c, "SELECT count(*) FROM appointments a WHERE" + where, rs -> rs.getInt(1), params).getFirst();
    }

    /** Mã nhân viên ({@code hotel} thì là mã phòng) đang bận trong khoảng giờ, bỏ qua lịch {@code exceptId}. */
    public Set<Integer> findBusy(Connection c, boolean hotel, OffsetDateTime from, OffsetDateTime to, long exceptId) throws SQLException {
        String column = hotel ? "a.room_id" : "a.employee_id";
        return new HashSet<>(Sql.query(c, "SELECT " + column + " FROM appointments a WHERE" + OPEN + "AND " + column + " IS NOT NULL AND a.starts_at < ? AND a.ends_at > ? AND a.id <> ?",
                rs -> rs.getInt(1), to, from, exceptId));
    }

    public long insert(Connection c, long petId, Long accountId, Integer employeeId, Integer roomId, OffsetDateTime from, OffsetDateTime to,
                       String status, String note, String requestId) throws SQLException {
        return Sql.query(c, """
                INSERT INTO appointments (pet_id, account_id, online, employee_id, room_id, starts_at, ends_at, status, note, request_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, rs -> rs.getLong(1), petId, accountId, accountId != null, employeeId, roomId, from, to, status, note, requestId).getFirst();
    }

    public void reschedule(Connection c, long id, Integer employeeId, Integer roomId, OffsetDateTime from, OffsetDateTime to, String note) throws SQLException {
        Sql.update(c, "UPDATE appointments SET employee_id = ?, room_id = ?, starts_at = ?, ends_at = ?, note = ? WHERE id = ?", employeeId, roomId, from, to, note, id);
    }

    /** @param note lý do khi hủy, ghi chú kết quả khi làm xong */
    public void setStatus(Connection c, long id, String status, String note) throws SQLException {
        String extra = switch (status) {
            case "CANCELLED" -> ", cancel_reason = ?";
            case "DONE" -> ", result_note = ?";
            default -> "";
        };
        if (extra.isEmpty()) Sql.update(c, "UPDATE appointments SET status = ? WHERE id = ?", status, id);
        else Sql.update(c, "UPDATE appointments SET status = ?" + extra + " WHERE id = ?", status, note, id);
    }

    public void replaceServices(Connection c, long id, List<ServiceLine> lines) throws SQLException {
        Sql.update(c, "DELETE FROM appointment_services WHERE appointment_id = ?", id);
        for (ServiceLine s : lines) {
            Sql.update(c, "INSERT INTO appointment_services (appointment_id, service_id, quantity, unit_price) VALUES (?, ?, ?, ?)", id, s.serviceId(), s.quantity(), s.unitPrice());
        }
    }

    /** Cân nặng vừa đổi: tính lại giá các lịch chưa làm xong, cùng mức với PetService.priceFor. */
    public void reprice(Connection c, long petId) throws SQLException {
        Sql.update(c, """
                UPDATE appointment_services x
                SET unit_price = CASE WHEN p.weight_kg < 5 THEN s.price_small WHEN p.weight_kg > 15 THEN s.price_large ELSE s.price_medium END
                FROM appointments a, pets p, services s
                WHERE a.id = x.appointment_id AND p.id = a.pet_id AND s.id = x.service_id AND a.pet_id = ? AND a.status IN ('PENDING', 'CONFIRMED', 'DOING')
                """, petId);
    }

    // ---------- Hóa đơn ----------

    public void charge(Connection c, long id, int orderId) throws SQLException {
        Sql.update(c, "UPDATE appointments SET order_id = ? WHERE id = ?", orderId, id);
    }

    /** Hóa đơn bị hủy: các lịch hẹn trong đó quay lại chờ tính tiền. */
    public void uncharge(Connection c, int orderId) throws SQLException {
        Sql.query(c, "SELECT id FROM appointments WHERE order_id = ? ORDER BY id FOR UPDATE", rs -> 1, orderId);
        Sql.update(c, "UPDATE appointments SET order_id = NULL WHERE order_id = ?", orderId);
    }

    public void insertOrderServices(Connection c, int orderId, List<ServiceLine> lines) throws SQLException {
        for (ServiceLine s : lines) {
            Sql.update(c, "INSERT INTO order_services (order_id, service_id, appointment_id, name, pet_name, quantity, unit_price, subtotal) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    orderId, s.serviceId(), s.appointmentId(), s.name(), s.petName(), s.quantity(), s.unitPrice(), s.subtotal());
        }
    }

    public List<ServiceLine> findOrderServices(Connection c, int orderId) throws SQLException {
        return Sql.query(c, "SELECT service_id, appointment_id, name, pet_name, quantity, unit_price, subtotal FROM order_services WHERE order_id = ? ORDER BY id",
                rs -> new ServiceLine(rs.getInt(1), rs.getObject(2, Long.class), rs.getString(3), rs.getString(4), rs.getInt(5), rs.getBigDecimal(6), rs.getBigDecimal(7)), orderId);
    }

    // ---------- Đọc ----------

    private static List<Appointment> find(Connection c, String where, Object... params) throws SQLException {
        List<Appointment> bare = Sql.query(c, SELECT + where, rs -> map(rs), params);
        if (bare.isEmpty()) return bare;
        Map<Long, List<ServiceLine>> lines = new HashMap<>();
        Sql.query(c, """
                SELECT x.appointment_id, x.service_id, s.name, p.name, x.quantity, x.unit_price
                FROM appointment_services x JOIN services s ON s.id = x.service_id JOIN appointments a ON a.id = x.appointment_id JOIN pets p ON p.id = a.pet_id
                WHERE x.appointment_id = ANY(?) ORDER BY s.name
                """, rs -> lines.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(new ServiceLine(rs.getInt(2), rs.getLong(1), rs.getString(3), rs.getString(4),
                rs.getInt(5), rs.getBigDecimal(6), rs.getBigDecimal(6).multiply(BigDecimal.valueOf(rs.getInt(5))))),
                c.createArrayOf("bigint", bare.stream().map(Appointment::id).toArray()));
        return bare.stream().map(a -> withServices(a, lines.getOrDefault(a.id(), List.of()))).toList();
    }

    private static Appointment withServices(Appointment a, List<ServiceLine> lines) {
        BigDecimal total = lines.stream().map(ServiceLine::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Appointment(a.id(), a.petId(), a.petName(), a.species(), a.breed(), a.weightKg(), a.allergies(), a.staffNote(), a.customerId(), a.ownerName(), a.ownerPhone(),
                a.employeeId(), a.employeeName(), a.roomId(), a.roomName(), a.startsAt(), a.endsAt(), a.status(), a.online(), a.note(), a.resultNote(), a.cancelReason(), a.orderCode(), lines, total);
    }

    private static Appointment map(ResultSet rs) throws SQLException {
        return new Appointment(rs.getLong("id"), rs.getLong("pet_id"), rs.getString("pet_name"), rs.getString("species"), rs.getString("breed"), rs.getBigDecimal("weight_kg"),
                rs.getString("allergies"), rs.getString("staff_note"), rs.getObject("customer_id", Integer.class), rs.getString("owner_name"), rs.getString("owner_phone"),
                rs.getObject("employee_id", Integer.class), rs.getString("employee_name"), rs.getObject("room_id", Integer.class), rs.getString("room_name"),
                rs.getObject("starts_at", OffsetDateTime.class), rs.getObject("ends_at", OffsetDateTime.class), rs.getString("status"), rs.getBoolean("online"),
                rs.getString("note"), rs.getString("result_note"), rs.getString("cancel_reason"), rs.getString("order_code"), List.of(), BigDecimal.ZERO);
    }
}
