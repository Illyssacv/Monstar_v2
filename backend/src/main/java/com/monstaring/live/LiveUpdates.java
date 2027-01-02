package com.monstaring.live;

import com.monstaring.log.Log;
import com.monstaring.security.SessionStore;
import jakarta.annotation.PreDestroy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Báo cho các màn hình nhân viên đang mở biết dữ liệu vừa đổi (Server-Sent Events) để chúng tự tải lại.
 * Tin chỉ có tên loại dữ liệu, không kèm nội dung: client đọc lại qua API thường nên vẫn đúng quyền.
 *
 * Service gọi {@link #publish} sau khi transaction đã commit. Việc gửi chạy ở luồng riêng (async),
 * nên một máy mạng chậm không làm chậm thao tác bán hàng.
 */
@Component
public class LiveUpdates {

    private static final Log log = Log.of(LiveUpdates.class);

    public enum Topic { ORDERS, PRODUCTS, STAFF, INBOX, SERVICES }

    private record Client(String token, SseEmitter emitter) {}

    private final SessionStore sessions;
    private final Set<Client> clients = ConcurrentHashMap.newKeySet();
    private final ExecutorService sender = Executors.newVirtualThreadPerTaskExecutor();

    public LiveUpdates(SessionStore sessions) { this.sessions = sessions; }

    public SseEmitter subscribe(String token) {
        Client client = new Client(token, new SseEmitter(0L));   // 0 = không tự hết hạn, ping bên dưới lo việc dọn
        Runnable forget = () -> clients.remove(client);
        client.emitter().onCompletion(forget);
        client.emitter().onTimeout(forget);
        client.emitter().onError(e -> forget.run());
        clients.add(client);
        log.debug("Thêm một máy vào kênh tự cập nhật, đang có {} máy", clients.size());
        send(client, SseEmitter.event().name("ready").data(""));
        return client.emitter();
    }

    public void publish(Topic... topics) {
        String names = Arrays.stream(topics).map(t -> t.name().toLowerCase()).collect(Collectors.joining(","));
        for (Client c : clients) send(c, SseEmitter.event().name("change").data(names));
    }

    /** Giữ kết nối sống qua proxy, và đóng kết nối của người đã đăng xuất / hết phiên / bị khóa. */
    @Scheduled(fixedRate = 20_000)
    void ping() {
        for (Client c : clients) {
            if (sessions.isActive(c.token())) send(c, SseEmitter.event().comment("ping"));
            else c.emitter().complete();
        }
    }

    private void send(Client client, SseEmitter.SseEventBuilder event) {
        sender.execute(() -> {
            try {
                client.emitter().send(event);
            } catch (Exception e) {      // máy đó đã đóng; khi mở lại nó tự kết nối và tải lại
                clients.remove(client);
                log.debug("Một máy ngắt kênh tự cập nhật, còn {} máy", clients.size());
            }
        });
    }

    @PreDestroy
    void close() {
        clients.forEach(c -> c.emitter().complete());
        sender.shutdown();
    }
}
