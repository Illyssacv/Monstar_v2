package com.monstaring.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Mã khuyến mãi. {@code kind}: PERCENT ({@code value} là số phần trăm) hoặc AMOUNT ({@code value} là số tiền).
 * Các giới hạn null là không giới hạn. {@code used}: số đơn chưa hủy đang dùng mã. Có hiệu lực tới hết ngày {@code endsOn}.
 */
public record Voucher(
        Integer id,
        String code,
        String name,
        String kind,
        BigDecimal value,
        BigDecimal maxDiscount,
        BigDecimal minOrder,
        LocalDate startsOn,
        LocalDate endsOn,
        Integer maxUses,
        Integer maxUsesPerCustomer,
        Boolean active,
        Integer used
) {
    private static final BigDecimal STEP = BigDecimal.valueOf(1000);

    /** Số tiền giảm cho tiền hàng {@code goods}, 0 nếu chưa đủ mức tối thiểu. Giảm theo % làm tròn xuống 1.000 đ. */
    public BigDecimal discountFor(BigDecimal goods) {
        if (goods.compareTo(minOrder) < 0) return BigDecimal.ZERO;
        if ("AMOUNT".equals(kind)) return value.min(goods);
        BigDecimal cut = goods.multiply(value).divide(STEP.multiply(BigDecimal.valueOf(100)), 0, RoundingMode.DOWN).multiply(STEP);
        return maxDiscount == null ? cut : cut.min(maxDiscount);
    }

    /** Phần khách được xem: không lộ số lượt. */
    public Voucher forShop() {
        return new Voucher(null, code, name, kind, value, maxDiscount, minOrder, startsOn, endsOn, null, maxUsesPerCustomer, null, null);
    }
}
