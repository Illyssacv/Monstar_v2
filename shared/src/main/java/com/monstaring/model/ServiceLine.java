package com.monstaring.model;

import java.math.BigDecimal;

/** Một dịch vụ trong lịch hẹn hoặc hóa đơn. {@code appointmentId}, {@code petName} null khi bán thẳng ở quầy, không qua lịch hẹn. */
public record ServiceLine(Integer serviceId, Long appointmentId, String name, String petName, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {}
