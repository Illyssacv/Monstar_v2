package com.monstaring.security;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Giới hạn số lượt theo cửa sổ trượt (sliding window log): mỗi khóa lưu thời điểm của từng lượt,
 * tại bất kỳ lúc nào cũng chỉ cho tối đa {@code max} lượt trong {@code window} vừa qua.
 * Khác với đếm theo từng phút cố định, không thể dồn gấp đôi số lượt ở ranh giới hai phút.
 * Lượt bị từ chối không được tính, nên cứ chờ đúng thời gian báo về là dùng tiếp được.
 *
 * Dữ liệu nằm trong RAM của một tiến trình, giống SessionStore.
 */
public class RateLimiter {

    private final int max;
    private final long window;
    private final LongSupplier nanoClock;
    private final ConcurrentHashMap<String, ArrayDeque<Long>> hits = new ConcurrentHashMap<>();
    private volatile long lastSweep;

    public RateLimiter(int max, Duration window) {
        this(max, window, System::nanoTime);
    }

    RateLimiter(int max, Duration window, LongSupplier nanoClock) {
        if (max < 1 || window.isNegative() || window.isZero()) {
            throw new IllegalArgumentException("Giới hạn phải có số lượt và thời gian lớn hơn 0");
        }
        this.max = max;
        this.window = window.toNanos();
        this.nanoClock = nanoClock;
        this.lastSweep = nanoClock.getAsLong();
    }

    /** Đọc cấu hình dạng "số lượt/số giây", ví dụ "10/900". */
    public static RateLimiter parse(String config) {
        try {
            String[] parts = config.split("/", 2);
            return new RateLimiter(Integer.parseInt(parts[0].trim()),
                    Duration.ofSeconds(Long.parseLong(parts[1].trim())));
        } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
            throw new IllegalStateException("Cấu hình rate-limit phải có dạng số lượt/số giây (vd. 10/900): " + config, e);
        }
    }

    /**
     * Ghi nhận một lượt nếu còn trong giới hạn.
     *
     * @return 0 nếu được phép, ngược lại là số giây phải chờ (luôn ≥ 1)
     */
    public long tryAcquire(String key) {
        long now = nanoClock.getAsLong();
        sweep(now);
        long[] wait = {0};
        hits.compute(key, (k, times) -> {      // compute khóa theo key nên hai request cùng lúc không lọt quá max
            if (times == null) times = new ArrayDeque<>();
            dropExpired(times, now);
            if (times.size() < max) times.addLast(now);
            else wait[0] = times.peekFirst() + window - now;
            return times;
        });
        return wait[0] == 0 ? 0 : Math.max(1, (wait[0] + 999_999_999L) / 1_000_000_000L);
    }

    /** Trả lại lượt vừa ghi nhận, khi lượt đó hóa ra không cần tính (vd. đăng nhập đúng). */
    public void release(String key) {
        hits.computeIfPresent(key, (k, times) -> {
            times.pollLast();
            return times.isEmpty() ? null : times;
        });
    }

    int trackedKeys() { return hits.size(); }

    /** Mỗi cửa sổ dọn một lần các khóa hết hạn để bộ nhớ không phình theo số IP từng ghé. */
    private void sweep(long now) {
        if (now - lastSweep < window) return;
        lastSweep = now;
        for (String key : hits.keySet()) {
            hits.computeIfPresent(key, (k, times) -> {
                dropExpired(times, now);
                return times.isEmpty() ? null : times;
            });
        }
    }

    private void dropExpired(ArrayDeque<Long> times, long now) {
        while (!times.isEmpty() && now - times.peekFirst() >= window) times.pollFirst();
    }
}
