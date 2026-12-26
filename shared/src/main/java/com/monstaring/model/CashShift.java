package com.monstaring.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Ca thu ngân. expectedCash = openingCash + cashIn − cashOut là số tiền phải có trong ngăn,
 * difference = countedCash − expectedCash (âm là thiếu). Ca đang mở thì các trường chốt ca là null.
 */
public record CashShift(
        Integer id,
        Integer employeeId,
        String employeeName,
        OffsetDateTime openedAt,
        BigDecimal openingCash,
        BigDecimal cashIn,
        BigDecimal cashOut,
        BigDecimal expectedCash,
        OffsetDateTime closedAt,
        String closedByName,
        BigDecimal countedCash,
        BigDecimal difference,
        String note
) {}
