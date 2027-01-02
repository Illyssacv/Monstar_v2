package com.monstaring.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Bảng pets. {@code ownerName}, {@code ownerPhone}: khách ở quầy, hoặc người tạo hồ sơ trên web khi chưa có khách ở quầy.
 * {@code food}: thức ăn quen dùng, null khi chưa cài. {@code dueCount}: số mũi tiêm đã quá hạn hoặc còn dưới 14 ngày.
 */
public record Pet(
        Long id,
        Integer customerId,
        String ownerName,
        String ownerPhone,
        String name,
        String species,          // DOG | CAT | OTHER
        String breed,
        String sex,              // MALE | FEMALE | null
        LocalDate birthDate,
        BigDecimal weightKg,
        Boolean neutered,
        String allergies,
        String staffNote,
        boolean remindVaccine,
        Food food,
        int dueCount
) {
    /** {@code lastBought} null khi chưa thấy hóa đơn nào của khách có món này; {@code nextOn} là ngày dự kiến hết. */
    public record Food(Integer productId, String productName, int days, boolean remind, LocalDate lastBought, LocalDate nextOn) {}
}
