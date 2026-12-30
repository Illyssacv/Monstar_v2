package com.monstaring.http;

import com.monstaring.dto.ClientLogRequest;
import com.monstaring.log.Log;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;

/** Ghi lỗi từ trình duyệt vào log. Nội dung do máy khách gửi nên bị cắt ngắn, che thông tin nhạy cảm và ghi dưới tên riêng. */
@Component
public class ClientLogs {

    private static final Map<String, Log> LOGS = Map.of("STAFF", Log.of("com.monstaring.WebNhanVien"), "SHOP", Log.of("com.monstaring.WebKhach"));

    private final RateLimits limits;

    public ClientLogs(RateLimits limits) { this.limits = limits; }

    public void write(ClientLogRequest r, HttpServletRequest request) {
        limits.clientLog(request);
        Log log = LOGS.get(Objects.toString(r.app(), ""));
        if (log == null) throw ApiException.badRequest("app chỉ nhận: STAFF, SHOP");
        String text = "Trang {}: {} | {}";
        Object[] args = {clean(r.page(), 200), clean(r.message(), 500), clean(r.stack(), 3000)};
        if ("PANIC".equals(r.level())) log.panic(text, args);
        else log.error(text, args);
    }

    private static String clean(String s, int max) { return s == null ? "" : LogText.cut(LogText.hideSecrets(s), max); }
}
