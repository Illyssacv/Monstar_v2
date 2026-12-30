package com.monstaring.http;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.monstaring.dto.ClientLogRequest;
import com.monstaring.log.Log;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LoggingTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger("com.monstaring");
    private final ListAppender<ILoggingEvent> lines = new ListAppender<>();
    private final ApiExceptionHandler errors = new ApiExceptionHandler();

    @BeforeEach
    void start() {
        logger.setLevel(Level.DEBUG);
        lines.start();
        logger.addAppender(lines);
    }

    @AfterEach
    void stop() {
        logger.detachAppender(lines);
        MDC.clear();
    }

    @Test
    void eachLevelIsDistinct() {
        Log log = Log.of("com.monstaring.Thu");
        log.debug("a");
        log.info("b");
        log.warn("c");
        log.error("d");
        log.panic("e");
        assertEquals(List.of("DEBUG", "INFO", "WARN", "ERROR", "PANIC"), levels());
    }

    @Test
    void valuesCannotForgeLogLines() {
        Log.of("com.monstaring.Thu").warn("Tên: {}", "a\r\n2026-12-30 INFO giả mạo\u001b[31m");
        assertEquals("Tên: a 2026-12-30 INFO giả mạo [31m", lines.list.getFirst().getFormattedMessage());
    }

    @Test
    void exceptionKeepsItsStackTrace() {
        Log.of("com.monstaring.Thu").error("Hỏng {}", "x", new IllegalStateException("lý do"));
        assertEquals("Hỏng x", lines.list.getFirst().getFormattedMessage());
        assertEquals("lý do", lines.list.getFirst().getThrowableProxy().getMessage());
    }

    @Test
    void severityMatchesTheProblem() {
        errors.database(new SQLException("lỗi cú pháp", "42601"));
        errors.database(new SQLException("mất kết nối", "08006"));
        errors.database(new SQLTransientConnectionException("hết kết nối"));
        errors.database(new SQLException("lô lệch tồn kho", "P0001"));
        errors.other(new IllegalStateException("x"));
        errors.other(new Exception("bọc", new OutOfMemoryError()));
        errors.api(ApiException.conflict("hết hàng"));
        assertEquals(List.of("ERROR", "PANIC", "PANIC", "PANIC", "ERROR", "PANIC", "DEBUG"), levels());
    }

    @Test
    void serverErrorCarriesTheRequestId() throws Exception {
        var response = new MockHttpServletResponse();
        var request = new MockHttpServletRequest("GET", "/api/shop/orders/abcdefghijklmnopqrstuvwxyz012345");
        request.addHeader("X-Request-Id", "tu-dat");
        request.setQueryString("q=0912345678");
        Object[] body = new Object[1];
        new RequestLog().doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest q, jakarta.servlet.ServletResponse r) {
                body[0] = errors.other(new IllegalStateException("x")).getBody();
            }
        });
        String id = response.getHeader("X-Request-Id");
        assertTrue(id.matches("[0-9a-f]{8}"), id);
        assertEquals(Map.of("error", "Lỗi máy chủ, mã lỗi " + id, "requestId", id), body[0]);
        assertEquals(id, lines.list.getFirst().getMDCPropertyMap().get("requestId"));
        assertNull(RequestLog.currentId(), "luồng dùng lại cho request sau thì không được mang mã cũ");
        String last = lines.list.getLast().getFormattedMessage();
        assertTrue(last.startsWith("GET /api/shop/orders/*** →"), last);
    }

    @Test
    void browserErrorsAreCleanedAndLimited() {
        var logs = new ClientLogs(new RateLimits("10/60", "10/60", "10/60", "2/60", "10/60", "10/60", Set.of()));
        var request = new MockHttpServletRequest();
        logs.write(new ClientLogRequest("SHOP", "PANIC", "Khách 0912345678\nxem đơn", "x".repeat(20) + " ".repeat(5000), "/orders/abcdefghijklmnopqrstuvwxyz012345"), request);
        String line = lines.list.getFirst().getFormattedMessage();
        assertEquals(List.of("PANIC"), levels());
        assertTrue(line.startsWith("Trang /orders/***: Khách 0********* xem đơn"), line);
        assertTrue(line.length() < 3200);
        assertThrows(ApiException.class, () -> logs.write(new ClientLogRequest("KHAC", "ERROR", "x", null, null), request));
        assertEquals(429, assertThrows(ApiException.class, () -> logs.write(new ClientLogRequest("SHOP", "ERROR", "x", null, null), request)).getStatus());
    }

    private List<String> levels() {
        return lines.list.stream().map(e -> e.getMarkerList() == null ? e.getLevel().toString() : e.getMarkerList().getFirst().getName()).toList();
    }
}
