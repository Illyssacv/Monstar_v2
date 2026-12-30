package com.monstaring.notify;

import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.util.Properties;

/** Gửi email chữ thường bằng SMTP, cấu hình bằng mail.* trong application.properties. */
@Component
public class Mailer {

    private static final String TIMEOUT_MS = "10000";

    private final JavaMailSenderImpl mail;      // null khi chưa cài
    private final String from, shopName;

    public Mailer(@Value("${mail.host}") String host, @Value("${mail.port}") int port,
                  @Value("${mail.username}") String username, @Value("${mail.password}") String password,
                  @Value("${mail.from}") String from, @Value("${mail.tls}") boolean tls,
                  @Value("${shop.name}") String shopName) {
        this.from = from.isBlank() ? username : from;
        this.shopName = shopName;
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
    public boolean configured() { return mail != null; }

    public String shopName() { return shopName; }

    /** @throws Exception nếu máy chủ email không nhận */
    public void send(String to, String subject, String text) throws Exception {
        MimeMessage message = mail.createMimeMessage();
        var m = new MimeMessageHelper(message, "UTF-8");
        m.setFrom(from, shopName);
        m.setTo(to);
        m.setSubject(subject);
        m.setText(text);
        mail.send(message);
    }
}
