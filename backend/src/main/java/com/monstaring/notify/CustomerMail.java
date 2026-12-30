package com.monstaring.notify;

import com.monstaring.log.Log;

import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Email báo tin cho khách, gửi ở luồng riêng sau khi việc đã lưu xong: máy chủ email chậm hay hỏng không làm chậm hay hỏng việc đó. */
@Component
public class CustomerMail {

    private static final Log log = Log.of(CustomerMail.class);

    private final Mailer mailer;
    private final ExecutorService sender = Executors.newVirtualThreadPerTaskExecutor();

    public CustomerMail(Mailer mailer) { this.mailer = mailer; }

    /** Chưa cài email, hoặc không có địa chỉ, thì bỏ qua. */
    public void later(String to, String subject, String text) {
        if (to == null || !mailer.configured()) return;
        sender.execute(() -> {
            try {
                mailer.send(to, subject, text + "\n\n" + mailer.shopName());
            } catch (Exception e) {
                log.warn("Chưa gửi được email báo tin cho khách", e);
            }
        });
    }

    @PreDestroy
    void close() { sender.close(); }
}
