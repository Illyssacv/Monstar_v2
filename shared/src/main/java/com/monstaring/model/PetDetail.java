package com.monstaring.model;

import java.util.List;

/** Hồ sơ đầy đủ của một thú cưng. {@code hasEmail}: chủ có email để nhận nhắc lịch. {@code suggestedDays}: chu kỳ mua lại tính từ các lần mua trước, null khi chưa đủ dữ liệu. */
public record PetDetail(Pet pet, List<Vaccination> vaccinations, List<Appointment> history, boolean hasEmail, Integer suggestedDays) {}
