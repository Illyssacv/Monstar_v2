package com.monstaring.service;

import com.monstaring.http.ApiException;
import com.monstaring.security.RateLimiter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Mã xác nhận 6 số, mỗi người một mã đang dùng. Mã hết hạn sau 5 phút, dùng một lần, và bị hủy khi nhập sai 5 lần
 * nên không dò được. Nằm trong RAM giống phiên đăng nhập của nhân viên: khởi động lại backend thì xin mã mới.
 *
 * @param <K> người nhận mã
 */
class OneTimeCodes<K> {

    static final int MINUTES = 5;
    static final long LIFETIME = Duration.ofMinutes(MINUTES).toNanos();
    private static final int MAX_WRONG = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    record Entry(String code, long createdAt, int wrong) {}

    private final ConcurrentHashMap<K, Entry> codes = new ConcurrentHashMap<>();
    private final RateLimiter requests;
    final LongSupplier nanoClock;

    /** @param requests số mã mỗi người xin được */
    OneTimeCodes(RateLimiter requests, LongSupplier nanoClock) {
        this.requests = requests;
        this.nanoClock = nanoClock;
    }

    /** Mã mới thay cho mã cũ của người này. */
    String create(K who) {
        long wait = requests.tryAcquire(String.valueOf(who));
        if (wait > 0) throw ApiException.tooManyRequests(wait);
        long now = nanoClock.getAsLong();
        codes.values().removeIf(e -> now - e.createdAt() >= LIFETIME);
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        codes.put(who, new Entry(code, now, 0));
        return code;
    }

    /** Mã còn dùng được, null nếu không có. */
    Entry find(K who) {
        Entry e = codes.get(who);
        return e == null || nanoClock.getAsLong() - e.createdAt() >= LIFETIME ? null : e;
    }

    /** Gửi mã không được thì bỏ mã và trả lại lượt. */
    void discard(K who) {
        codes.remove(who);
        requests.release(String.valueOf(who));
    }

    /** Đúng thì mã mất hiệu lực luôn; sai, hết hạn hoặc chưa xin mã thì ném lỗi. */
    void use(K who, String input) {
        String typed = Validate.required(input, "Mã xác nhận").replace(" ", "");
        ApiException[] error = {null};
        codes.compute(who, (key, e) -> {      // khóa theo người nên một mã không dùng được hai lần cùng lúc
            if (e == null || nanoClock.getAsLong() - e.createdAt() >= LIFETIME) {
                error[0] = ApiException.badRequest("Mã đã hết hạn hoặc chưa được gửi, hãy bấm Gửi mã");
                return null;
            }
            if (MessageDigest.isEqual(e.code().getBytes(StandardCharsets.UTF_8), typed.getBytes(StandardCharsets.UTF_8))) return null;
            int left = MAX_WRONG - e.wrong() - 1;
            error[0] = ApiException.badRequest(left > 0 ? "Mã không đúng, còn " + left + " lần thử" : "Nhập sai quá nhiều lần, hãy bấm Gửi mã để nhận mã mới");
            return left > 0 ? new Entry(e.code(), e.createdAt(), e.wrong() + 1) : null;
        });
        if (error[0] != null) throw error[0];
    }
}
