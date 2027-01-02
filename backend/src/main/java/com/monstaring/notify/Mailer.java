package com.monstaring.notify;

import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Gửi email chữ thường, cấu hình bằng mail.* trong application.properties. Có mail.brevo-key thì gửi qua API của Brevo
 * (cho nơi chặn cổng SMTP, như Railway), không thì gửi bằng SMTP.
 */
@Component
public class Mailer {

    private static final String TIMEOUT_MS = "10000";

    private final JavaMailSenderImpl mail;      // null khi không gửi bằng SMTP
    private final RestClient brevo;             // null khi không gửi qua Brevo
    private final String from, shopName;

    public Mailer(@Value("${mail.host}") String host, @Value("${mail.port}") int port,
                  @Value("${mail.username}") String username, @Value("${mail.password}") String password,
                  @Value("${mail.from}") String from, @Value("${mail.tls}") boolean tls,
                  @Value("${mail.brevo-key}") String brevoKey, @Value("${mail.brevo-url}") String brevoUrl,
                  @Value("${shop.name}") String shopName) {
        this.from = (from.isBlank() ? username : from).trim();
        this.shopName = shopName;
        if (!brevoKey.isBlank()) {
            if (this.from.isEmpty()) throw new IllegalStateException("Có mail.brevo-key thì phải đặt mail.from là địa chỉ người gửi đã xác minh ở Brevo");
            mail = null;
            brevo = brevo(brevoUrl.trim(), brevoKey.trim());
            return;
        }
        brevo = null;
        if (host.isBlank()) {
            mail = null;
            return;
        }
        mail = new JavaMailSenderImpl();
        mail.setHost(host.trim());
        mail.setPort(port);
        mail.setDefaultEncoding("UTF-8");
        Properties p = mail.getJavaMailProperties();
        for (String key : new String[]{"connectiontimeout", "timeout", "writetimeout"}) p.setProperty("mail.smtp." + key, TIMEOUT_MS);
        if (!username.isBlank()) {
            mail.setUsername(username);
            mail.setPassword(password);
            p.setProperty("mail.smtp.auth", "true");
        }
        if (tls && port == 465) {
            p.setProperty("mail.smtp.ssl.enable", "true");
        } else if (tls) {
            p.setProperty("mail.smtp.starttls.enable", "true");
            p.setProperty("mail.smtp.starttls.required", "true");   // máy chủ không có TLS thì thôi, không gửi mật khẩu trần
        }
    }

    /** Cửa hàng đã cài email chưa. */
    public boolean configured() { return mail != null || brevo != null; }

    public String shopName() { return shopName; }

    /** @throws Exception nếu máy chủ email không nhận */
    public void send(String to, String subject, String text) throws Exception {
        if (brevo != null) {
            brevo.post().uri("/v3/smtp/email")
                    .body(Map.of("sender", Map.of("name", shopName, "email", from), "to", List.of(Map.of("email", to)),
                            "subject", subject, "textContent", text))
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, response) -> {
                        throw new IOException("Brevo không nhận email, mã lỗi " + response.getStatusCode().value());   // nội dung trả về có thể chứa địa chỉ của khách
                    })
                    .toBodilessEntity();
            return;
        }
        MimeMessage message = mail.createMimeMessage();
        var m = new MimeMessageHelper(message, "UTF-8");
        m.setFrom(from, shopName);
        m.setTo(to);
        m.setSubject(subject);
        m.setText(text);
        mail.send(message);
    }

    private static RestClient brevo(String url, String key) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofMillis(Long.parseLong(TIMEOUT_MS)));
        return RestClient.builder().requestFactory(factory).baseUrl(url).defaultHeader("api-key", key).defaultHeader("Accept", "application/json").build();
    }
}
