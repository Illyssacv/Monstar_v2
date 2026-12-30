package com.example.demofx.api;

import com.monstaring.log.Log;
import javafx.application.Platform;
import javafx.scene.Node;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Nhận tin "dữ liệu vừa đổi" từ {@code GET /api/events} trên một luồng nền suốt phiên đăng nhập,
 * mất kết nối thì tự nối lại. Màn hình đăng ký bằng {@link #refresh} để tự tải lại.
 */
public final class LiveUpdates {

    private static final Log log = Log.of(LiveUpdates.class);

    public static final String ORDERS = "orders";
    public static final String PRODUCTS = "products";

    private record Listener(Node view, Set<String> topics, Runnable onChange) {}

    private final ApiClient api;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private volatile Thread worker;

    LiveUpdates(ApiClient api) { this.api = api; }

    /** Gọi {@code onChange} trên UI thread mỗi khi một loại dữ liệu trong {@code topics} đổi, tới khi rời màn hình. */
    public void refresh(Node view, Runnable onChange, String... topics) {
        listeners.add(new Listener(view, Set.of(topics), onChange));
        view.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) listeners.removeIf(l -> l.view() == view);
        });
    }

    void start() {
        stop();
        Thread t = new Thread(this::run, "live-updates");
        t.setDaemon(true);
        worker = t;
        t.start();
    }

    void stop() {
        Thread t = worker;
        worker = null;
        listeners.clear();
        if (t != null) t.interrupt();
    }

    private void run() {
        Thread me = Thread.currentThread();
        boolean[] missed = {false};     // đã có lúc mất kết nối thì khi nối lại phải tải lại hết
        String[] event = {""};
        long delay = 1000;
        while (worker == me) {
            long openedAt = System.currentTimeMillis();
            try {
                api.streamLines("/events", line -> {
                    if (worker != me) return;
                    if (line.startsWith("event:")) event[0] = line.substring(6).trim();
                    else if (line.startsWith("data:")) handle(event[0], line.substring(5).trim(), missed[0]);
                });
            } catch (ApiClientException e) {
                if (e.getStatus() == 401) return;   // hết phiên: ApiClient đã đưa về màn đăng nhập
                log.debug("Mất kênh tự cập nhật, nối lại sau {} ms: {}", delay, e.getMessage());
            }
            missed[0] = true;
            if (System.currentTimeMillis() - openedAt > 30_000) delay = 1000;
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                return;
            }
            delay = Math.min(delay * 2, 30_000);
        }
    }

    private void handle(String event, String data, boolean missed) {
        if (event.equals("change")) notifyListeners(Arrays.asList(data.split(",")));
        else if (event.equals("ready") && missed) notifyListeners(null);
    }

    /** @param topics null nghĩa là mọi loại dữ liệu */
    private void notifyListeners(List<String> topics) {
        Platform.runLater(() -> {
            for (Listener l : listeners) {
                if (topics == null || topics.stream().anyMatch(l.topics()::contains)) l.onChange().run();
            }
        });
    }
}
