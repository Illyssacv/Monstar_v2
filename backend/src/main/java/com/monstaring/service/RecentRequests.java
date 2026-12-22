package com.monstaring.service;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chống làm hai lần khi client gửi lại cùng một yêu cầu (bấm đúp, mạng rớt lúc chờ trả lời).
 * Yêu cầu trùng mã sẽ chờ lần đầu xong rồi nhận đúng kết quả của lần đó. Lần đầu lỗi thì mã được
 * dùng lại để thử tiếp. Nhớ trong RAM, đủ cho việc gửi lại trong vài phút.
 */
class RecentRequests<T> {

    @FunctionalInterface
    interface Work<T> {
        T run() throws SQLException;
    }

    private record Entry<T>(CompletableFuture<T> result, Instant at) {}

    private final ConcurrentHashMap<String, Entry<T>> entries = new ConcurrentHashMap<>();
    private final Duration keep;

    RecentRequests(Duration keep) { this.keep = keep; }

    T once(String key, Work<T> work) throws SQLException {
        Instant now = Instant.now();
        entries.values().removeIf(e -> e.result().isDone() && e.at().plus(keep).isBefore(now));

        Entry<T> mine = new Entry<>(new CompletableFuture<>(), now);
        Entry<T> first = entries.putIfAbsent(key, mine);
        if (first != null) return await(first.result());

        try {
            T result = work.run();
            mine.result().complete(result);
            return result;
        } catch (Throwable e) {
            entries.remove(key, mine);
            mine.result().completeExceptionally(e);
            throw e;
        }
    }

    private static <T> T await(CompletableFuture<T> result) throws SQLException {
        try {
            return result.join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof SQLException s) throw s;
            throw e;
        }
    }
}
