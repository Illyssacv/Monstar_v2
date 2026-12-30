package com.monstaring.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Thêm hoặc sửa hồ sơ thú cưng. Web khách không gửi được {@code customerId} và {@code staffNote}: backend bỏ qua. */
public record PetRequest(
        Integer customerId,
        String name,
        String species,
        String breed,
        String sex,
        LocalDate birthDate,
        BigDecimal weightKg,
        Boolean neutered,
        String allergies,
        String staffNote,
        Boolean remindVaccine,
        Boolean remindFood       // chỉ web khách gửi, nhân viên cài ở phần thức ăn
) {}
