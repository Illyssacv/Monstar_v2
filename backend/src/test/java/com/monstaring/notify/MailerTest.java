package com.monstaring.notify;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/** Gửi email qua Brevo, với máy chủ giả lập theo định dạng trong tài liệu của họ. */
class MailerTest {

    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private int status = 201;
    private String reply = "{\"messageId\":\"<1@smtp-relay.mailin.fr>\"}";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            requests.add(ex.getRequestMethod() + " " + ex.getRequestURI() + " " + ex.getRequestHeaders().getFirst("Api-key"));
            requests.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = reply.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "application/json");
            ex.sendResponseHeaders(status, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() { server.stop(0); }

    private Mailer mailer(String host, String from, String key) {
        return new Mailer(host, 587, "", "", from, true, key, "http://127.0.0.1:" + server.getAddress().getPort(), "Mèo & \"Cún\"");
    }

    @Test
    void sendsThroughBrevoEvenWhenSmtpIsAlsoSet() throws Exception {
        Mailer mailer = mailer("smtp.example.com", " shop@example.com ", "khoa-thu");
        assertTrue(mailer.configured());
        mailer.send("khach@example.com", "Mã đăng nhập: 123456", "Dòng một\n\nDòng \"hai\"");

        assertEquals("POST /v3/smtp/email khoa-thu", requests.get(0));
        var json = JsonMapper.builder().build();
        assertEquals(json.readTree("""
                {"sender":{"name":"Mèo & \\"Cún\\"","email":"shop@example.com"},"to":[{"email":"khach@example.com"}],
                 "subject":"Mã đăng nhập: 123456","textContent":"Dòng một\\n\\nDòng \\"hai\\""}"""), json.readTree(requests.get(1)));
    }

    @Test
    void refusedEmailIsAnErrorWithoutTheCustomerAddressOrKey() {
        status = 400;
        reply = "{\"code\":\"invalid_parameter\",\"message\":\"khach@example.com is not valid\"}";
        Exception e = assertThrows(Exception.class, () -> mailer("", "shop@example.com", "khoa-thu").send("khach@example.com", "a", "b"));
        for (Throwable t = e; t != null; t = t.getCause()) assertFalse(String.valueOf(t.getMessage()).matches("(?s).*(khach@|khoa-thu).*"), t.toString());
        assertTrue(e.toString().contains("400") || String.valueOf(e.getCause()).contains("400"), e.toString());
    }

    @Test
    void offWithoutKeyOrHostAndKeyNeedsASender() {
        assertFalse(mailer("", "shop@example.com", "").configured());
        assertTrue(mailer("smtp.example.com", "", "").configured());
        assertThrows(IllegalStateException.class, () -> mailer("", "", "khoa-thu"));
    }
}
