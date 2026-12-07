package com.monstaring.dto;

import java.time.LocalDate;

public record ScheduleRequest(Integer employeeId, Integer shiftTypeId, LocalDate workDate) {}
