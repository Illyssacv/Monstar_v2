package com.monstaring.domain.model;

import java.time.LocalTime;

/** Bảng shift_types. */
public record ShiftType(Integer id, String name, LocalTime startTime, LocalTime endTime) {}
