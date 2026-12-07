package com.example.demofx.api;

import javafx.application.Platform;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Chạy tác vụ gọi API trên background thread và trả kết quả về JavaFX Application Thread.
 */
public final class FxAsync {

    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "fx-api-worker");
        t.setDaemon(true);
        return t;
    });

    private FxAsync() {}

    public static <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<String> onError) {
        POOL.submit(() -> {
            try {
                T result = work.call();
                Platform.runLater(() -> {
                    if (onSuccess != null) onSuccess.accept(result);
                });
            } catch (Throwable ex) {
                String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                Platform.runLater(() -> {
                    if (onError != null) onError.accept(msg);
                });
            }
        });
    }

    public static void runVoid(ThrowingRunnable work, Runnable onSuccess, Consumer<String> onError) {
        run(() -> {
            work.run();
            return null;
        }, ignored -> {
            if (onSuccess != null) onSuccess.run();
        }, onError);
    }

    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Exception;
    }

    public static void shutdown() {
        POOL.shutdownNow();
    }
}
