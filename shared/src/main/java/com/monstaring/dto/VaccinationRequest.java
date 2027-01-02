package com.monstaring.dto;

import java.time.LocalDate;

public record VaccinationRequest(String name, LocalDate givenOn, LocalDate nextOn) {}
