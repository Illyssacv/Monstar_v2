package com.monstaring.model;

import java.time.LocalDate;

/** Bảng pet_vaccinations. {@code latest}: mũi mới nhất của loại này, chỉ mũi đó mới được nhắc. */
public record Vaccination(Long id, String name, LocalDate givenOn, LocalDate nextOn, boolean latest) {}
