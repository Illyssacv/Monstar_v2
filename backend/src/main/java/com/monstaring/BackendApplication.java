package com.monstaring;

import com.monstaring.log.Log;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.scheduling.annotation.EnableScheduling;

/** REST API của cửa hàng. Đăng nhập dùng token riêng nên tắt tài khoản mặc định của Spring Security. */
@EnableScheduling
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class BackendApplication {

    private static final Log log = Log.of(BackendApplication.class);

    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> log.panic("Luồng {} dừng vì lỗi không ai xử lý", thread.getName(), e));
        SpringApplication app = new SpringApplication(BackendApplication.class);
        app.addListeners((ApplicationListener<ApplicationFailedEvent>) event ->
                log.panic("Backend không khởi động được: {}", NestedExceptionUtils.getMostSpecificCause(event.getException()).getMessage()));
        app.run(args);
    }
}
