package com.monstaring.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Bảng appointments. Lịch làm theo giờ có {@code employeeId}, lịch khách sạn có {@code roomId}.
 * {@code ownerName}, {@code ownerPhone} null khi người xem không cần biết. {@code orderCode}: hóa đơn đã tính tiền.
 */
public record Appointment(
        Long id,
        Long petId,
        String petName,
        String species,
        String breed,
        BigDecimal weightKg,
        String allergies,
        String staffNote,
        Integer customerId,
        String ownerName,
        String ownerPhone,
        Integer employeeId,
        String employeeName,
        Integer roomId,
        String roomName,
        OffsetDateTime startsAt,
        OffsetDateTime endsAt,
        String status,
        boolean online,
        String note,
        String resultNote,
        String cancelReason,
        String orderCode,
        List<ServiceLine> services,
        BigDecimal total
) {
    public boolean hotel() { return roomId != null; }

    /** Cho người làm dịch vụ: không có thông tin liên hệ của khách và giá. */
    public Appointment forWorker() {
        List<ServiceLine> lines = services.stream().map(s -> new ServiceLine(s.serviceId(), null, s.name(), null, s.quantity(), null, null)).toList();
        return new Appointment(id, petId, petName, species, breed, weightKg, allergies, staffNote, null, null, null, employeeId, employeeName, roomId, roomName,
                startsAt, endsAt, status, online, note, resultNote, null, null, lines, null);
    }

    /** Cho chủ trên web: không có ghi chú nội bộ và tên nhân viên. */
    public Appointment forCustomer() {
        return new Appointment(id, petId, petName, species, breed, weightKg, allergies, null, null, null, null, null, null, roomId, null,
                startsAt, endsAt, status, online, note, resultNote, cancelReason, null, services, total);
    }
}
