package com.monstaring.dto;

import java.time.LocalDate;

public record LeaveRequest(LocalDate startDate, LocalDate endDate, String reason) {}
