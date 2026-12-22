package com.monstaring.security;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class RateLimiterTest {

    private long now;
    private final RateLimiter limiter = new RateLimiter(3, Duration.ofSeconds(60), () -> now);

    private void atSecond(double s) { now = (long) (s * 1_000_000_000L); }

    @Test
    void blocksOverLimitAndReportsWait() {
        for (int s : new int[]{0, 10, 20}) { atSecond(s); assertEquals(0, limiter.tryAcquire("a")); }
        atSecond(30);
        assertEquals(30, limiter.tryAcquire("a"));
        assertEquals(0, limiter.tryAcquire("b"), "khóa khác không bị ảnh hưởng");
    }

    @Test
    void windowSlidesInsteadOfResetting() {
        atSecond(50); limiter.tryAcquire("a");
        atSecond(55); limiter.tryAcquire("a");
        atSecond(59); limiter.tryAcquire("a");
        atSecond(61);  // đếm theo phút cố định thì đã được làm mới ở giây 60
        assertEquals(49, limiter.tryAcquire("a"));
        atSecond(110); // lượt ở giây 50 vừa hết hạn: đúng một chỗ trống
        assertEquals(0, limiter.tryAcquire("a"));
        assertTrue(limiter.tryAcquire("a") > 0);
    }

    @Test
    void releaseGivesTheSlotBack() {
        for (int i = 0; i < 10; i++) {
            assertEquals(0, limiter.tryAcquire("a"));
            limiter.release("a");
        }
        assertEquals(0, limiter.trackedKeys());
    }

    @Test
    void forgetsIdleKeys() {
        for (int i = 0; i < 100; i++) limiter.tryAcquire("ip" + i);
        atSecond(61);
        limiter.tryAcquire("moi");
        assertEquals(1, limiter.trackedKeys());
    }

    @Test
    void concurrentRequestsCannotExceedLimit() throws Exception {
        RateLimiter real = new RateLimiter(50, Duration.ofMinutes(5));
        try (var pool = Executors.newFixedThreadPool(16)) {
            Callable<Long> hit = () -> real.tryAcquire("a");
            long allowed = 0;
            for (var f : pool.invokeAll(IntStream.range(0, 2000).mapToObj(i -> hit).toList())) if (f.get() == 0) allowed++;
            assertEquals(50, allowed);
        }
    }

    @Test
    void rejectsBadConfig() {
        assertEquals(0, RateLimiter.parse(" 10/900 ").tryAcquire("a"));
        for (String bad : new String[]{"", "10", "10/", "a/b", "0/60", "5/0"}) {
            assertThrows(IllegalStateException.class, () -> RateLimiter.parse(bad), bad);
        }
    }
}
