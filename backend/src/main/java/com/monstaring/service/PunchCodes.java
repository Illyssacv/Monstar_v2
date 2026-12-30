package com.monstaring.service;

import com.monstaring.http.ApiException;
import com.monstaring.model.Inbox;
import com.monstaring.security.RateLimiter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Mã chấm công 6 số, mỗi nhân viên một mã đang dùng. Mã hết hạn sau 5 phút, dùng một lần, và bị hủy khi nhập sai 5 lần
 * nên không dò được. Nằm trong RAM giống phiên đăng nhập: khởi động lại backend thì xin mã mới.
 */
@Component
class PunchCodes {

    static final int MINUTES = 5;
    private static final int MAX_WRONG = 5;
    private static final long LIFETIME = Duration.ofMinutes(MINUTES).toNanos();
    private static final SecureRandom RANDOM = new SecureRandom();

    private record Entry(String code, long createdAt, int wrong) {}

    private final ConcurrentHashMap<Integer, Entry> codes = new ConcurrentHashMap<>();
    private final RateLimiter requests;
    private final LongSupplier nanoClock;

    /** @param limit số mã mỗi nhân viên xin được, dạng số lượt/số giây */
    @Autowired
    PunchCodes(@Value("${rate-limit.attendance-code}") String limit) { this(RateLimiter.parse(limit), System::nanoTime); }

    PunchCodes(RateLimiter requests, LongSupplier nanoClock) {
        this.requests = requests;
        this.nanoClock = nanoClock;
    }

    /** Mã mới thay cho mã cũ của nhân viên này. */
    String create(int employeeId) {
        long wait = requests.tryAcquire(String.valueOf(employeeId));
        if (wait > 0) throw ApiException.tooManyRequests(wait);
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        codes.put(employeeId, new Entry(code, nanoClock.getAsLong(), 0));
        return code;
    }

    /** Mã còn dùng được của nhân viên, null nếu không có. Chỉ đưa cho chính nhân viên đó. */
    Inbox.Code active(int employeeId) {
        Entry e = codes.get(employeeId);
        if (e == null) return null;
        long left = LIFETIME - (nanoClock.getAsLong() - e.createdAt());
        return left <= 0 ? null : new Inbox.Code(e.code(), OffsetDateTime.now().plusNanos(left));
    }

    /** Đúng thì mã mất hiệu lực luôn; sai, hết hạn hoặc chưa xin mã thì ném lỗi. */
    void use(int employeeId, String input) {
        String typed = Validate.required(input, "Mã chấm công").replace(" ", "");
        ApiException[] error = {null};
        codes.compute(employeeId, (id, e) -> {      // khóa theo nhân viên nên một mã không dùng được hai lần cùng lúc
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
