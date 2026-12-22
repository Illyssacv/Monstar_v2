package com.monstaring.service;

import com.monstaring.http.ApiException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class RecentRequestsTest {

    private final RecentRequests<Integer> recent = new RecentRequests<>(Duration.ofMinutes(1));
    private final AtomicInteger runs = new AtomicInteger();

    @Test
    void sameKeyRunsOnceEvenAtTheSameTime() throws Exception {
        Callable<Integer> call = () -> recent.once("a", () -> {
            try { Thread.sleep(50); } catch (InterruptedException ignored) { }
            return runs.incrementAndGet();
        });
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var f : pool.invokeAll(IntStream.range(0, 8).mapToObj(i -> call).toList())) assertEquals(1, f.get());
        }
        assertEquals(2, recent.once("b", runs::incrementAndGet));
    }

    @Test
    void failureIsNotRemembered() throws Exception {
        assertThrows(ApiException.class, () -> recent.once("a", () -> { throw ApiException.conflict("hết hàng"); }));
        assertEquals(1, recent.once("a", runs::incrementAndGet));
    }

    @Test
    void forgetsOldResults() throws Exception {
        var shortLived = new RecentRequests<Integer>(Duration.ZERO);
        shortLived.once("a", runs::incrementAndGet);
        Thread.sleep(5);
        assertEquals(2, shortLived.once("a", runs::incrementAndGet));
    }
}
