package com.monstaring.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * Luật tích và đổi điểm. {@code pointValue}: một điểm đổi được bao nhiêu đồng, 0 là không cho đổi.
 * Điểm đổi theo bội số của {@code redeemStep} để tiền giảm luôn chẵn nghìn. {@code tiers} xếp từ hạng thấp lên cao.
 */
public record LoyaltyPolicy(BigDecimal vndPerPoint, BigDecimal pointValue, int redeemStep, List<Tier> tiers) {

    /** @param rate hệ số nhân điểm khi tích */
    public record Tier(String name, BigDecimal minSpent, BigDecimal rate) {}

    public Tier tierFor(BigDecimal spent) {
        return tiers.stream().filter(t -> spent.compareTo(t.minSpent()) >= 0).reduce((a, b) -> b).orElseThrow();
    }

    public int pointsFor(BigDecimal amount, BigDecimal rate) {
        return amount.multiply(rate).divideToIntegralValue(vndPerPoint).intValue();
    }

    public BigDecimal discountFor(int points) {
        return pointValue.multiply(BigDecimal.valueOf(points));
    }

    /** Số điểm nhiều nhất dùng được khi còn phải trả {@code due}. */
    public int maxPoints(int balance, BigDecimal due) {
        if (pointValue.signum() == 0 || due.signum() <= 0) return 0;
        int points = due.divideToIntegralValue(pointValue).min(BigDecimal.valueOf(balance)).intValue();
        return points - points % redeemStep;
    }
}
