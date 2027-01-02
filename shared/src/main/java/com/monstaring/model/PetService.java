package com.monstaring.model;

import java.math.BigDecimal;

/** Bảng services. {@code kind}: GROOM làm theo giờ, {@code minutes} phút; HOTEL tính theo đêm, minutes null. */
public record PetService(
        Integer id,
        String name,
        String kind,
        Integer minutes,
        BigDecimal priceSmall,
        BigDecimal priceMedium,
        BigDecimal priceLarge,
        Boolean online
) {
    private static final BigDecimal SMALL_BELOW = BigDecimal.valueOf(5), LARGE_ABOVE = BigDecimal.valueOf(15);

    /** Dưới 5 kg, từ 5 tới 15 kg, trên 15 kg. */
    public BigDecimal priceFor(BigDecimal weightKg) {
        if (weightKg.compareTo(SMALL_BELOW) < 0) return priceSmall;
        return weightKg.compareTo(LARGE_ABOVE) > 0 ? priceLarge : priceMedium;
    }

    public boolean hotel() { return "HOTEL".equals(kind); }
}
