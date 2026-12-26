package com.monstaring.dto;

import java.math.BigDecimal;

public record CloseShiftRequest(BigDecimal countedCash, String note) {}
