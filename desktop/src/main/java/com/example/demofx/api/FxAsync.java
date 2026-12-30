package com.example.demofx.api;

import com.monstaring.log.Log;
import javafx.application.Platform;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Chạy tác vụ gọi API trên background thread và trả kết quả về JavaFX Application Thread.
 */
public final class FxAsync {

    private static final Log log = Log.of(FxAsync.class);

    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "fx-api-worker");
        t.setDaemon(true);
        return t;
    });

    private FxAsync() {}

    /**
     * Thực thi tác vụ có giá trị trả về trên worker pool và đẩy callback về JavaFX Application Thread.
     *
     * @param work      tác vụ chạy nền (ví dụ gọi {@link ApiClient})
     * @param onSuccess callback chạy trên UI thread khi thành công
     * @param onError   callback chạy trên UI thread nhận thông báo lỗi khi thất bại
     * @param <T>       kiểu kết quả trả về
     */
    public static <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<String> onError) {
        POOL.submit(() -> {
            try {
                T result = work.call();
                Platform.runLater(() -> {
                    if (onSuccess != null) onSuccess.accept(result);
                });
            } catch (Throwable ex) {
                // Lỗi gọi API đã được ApiClient ghi rồi
                if (!(ex instanceof ApiClientException)) log.error("Tác vụ nền thất bại", ex);
                String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                Platform.runLater(() -> {
                    if (onError != null) onError.accept(msg);
                });
            }
        });
    }

    /**
     * Thực thi tác vụ không có giá trị trả về trên worker pool.
     *
     * @param work      tác vụ chạy nền
     * @param onSuccess callback chạy trên UI thread khi hoàn tất
     * @param onError   callback chạy trên UI thread nhận thông báo lỗi khi thất bại
     */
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
