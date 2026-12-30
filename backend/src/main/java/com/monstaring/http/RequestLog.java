package com.monstaring.http;

import com.monstaring.log.Log;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Gắn cho mỗi request một mã 8 ký tự: có trong mọi dòng log của request đó, trong header X-Request-Id và trong câu báo lỗi
 * máy chủ, nên người dùng đọc mã là tìm ra đúng chỗ lỗi.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLog extends OncePerRequestFilter {

    private static final Log log = Log.of(RequestLog.class);
    private static final String REQUEST_ID = "requestId", USER = "user";
    private static final long SLOW_MS = 3000;

    /** Mã của request đang chạy trên luồng này. */
    public static String currentId() { return MDC.get(REQUEST_ID); }

    /** Ghi tên đăng nhập vào các dòng log còn lại của request. */
    public static void setUser(String username) { MDC.put(USER, username); }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String id = "%08x".formatted(ThreadLocalRandom.current().nextInt());     // không lấy mã do client gửi
        MDC.put(REQUEST_ID, id);
        response.setHeader("X-Request-Id", id);
        long start = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            long ms = (System.nanoTime() - start) / 1_000_000;
            // Không ghi phần sau dấu "?": có thể chứa tên, số điện thoại khách hoặc mã bảo mật
            String path = LogText.hideSecrets(request.getRequestURI());
            if (ms >= SLOW_MS) log.warn("Request chậm: {} {} → {} trong {} ms", request.getMethod(), path, response.getStatus(), ms);
            else log.debug("{} {} → {} trong {} ms", request.getMethod(), path, response.getStatus(), ms);
            MDC.clear();
        }
    }
}
