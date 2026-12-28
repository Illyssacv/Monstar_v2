package com.monstaring.loyalty;

import com.monstaring.model.LoyaltyPolicy;
import com.monstaring.model.LoyaltyPolicy.Tier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Luật tích điểm, đổi điểm và các hạng thành viên, đọc từ loyalty.* trong application.properties. */
@Component
public class Loyalty {

    private static final BigDecimal VND_PER_POINT = BigDecimal.valueOf(10_000);
    private static final BigInteger THOUSAND = BigInteger.valueOf(1000);

    private final LoyaltyPolicy policy;

    /** @param tiers "Tên:tổng chi tiêu từ:hệ số điểm", cách nhau dấu phẩy, phải có một hạng bắt đầu từ 0 */
    public Loyalty(@Value("${loyalty.point-value}") int pointValue, @Value("${loyalty.tiers}") String tiers) {
        if (pointValue < 0) throw new IllegalArgumentException("loyalty.point-value không được âm");
        int step = pointValue == 0 ? 1 : THOUSAND.divide(THOUSAND.gcd(BigInteger.valueOf(pointValue))).intValue();
        policy = new LoyaltyPolicy(VND_PER_POINT, BigDecimal.valueOf(pointValue), step, parse(tiers));
    }

    public LoyaltyPolicy policy() { return policy; }

    private static List<Tier> parse(String text) {
        List<Tier> tiers;
        try {
            tiers = Arrays.stream(text.split(",")).map(t -> t.trim().split(":"))
                    .map(p -> new Tier(p[0].trim(), new BigDecimal(p[1].trim()), new BigDecimal(p[2].trim())))
                    .sorted(Comparator.comparing(Tier::minSpent)).toList();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("loyalty.tiers phải có dạng Tên:chi tiêu từ:hệ số, ví dụ Bạc:2000000:1.2", e);
        }
        if (tiers.getFirst().minSpent().signum() != 0) throw new IllegalArgumentException("loyalty.tiers cần một hạng bắt đầu từ 0");
        if (tiers.stream().anyMatch(t -> t.rate().signum() < 0 || t.rate().scale() > 2 || t.rate().compareTo(BigDecimal.valueOf(99)) > 0)) {
            throw new IllegalArgumentException("Hệ số điểm trong loyalty.tiers phải từ 0 tới 99, tối đa 2 số lẻ");
        }
        return tiers;
    }
}
