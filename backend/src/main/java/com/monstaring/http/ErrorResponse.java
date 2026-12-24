package com.monstaring.http;

import com.monstaring.security.Session;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Map;

/** Ghi lỗi dạng {"error": "..."} từ các filter bảo mật, nơi chưa vào tới controller. */
@Component
public class ErrorResponse {

    /** Lý do bị từ chối, tùy người đang đăng nhập. */
    public static String forbidden() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof Session s && s.mustChangePassword()
                ? "Bạn cần đổi mật khẩu trước khi dùng tiếp"
                : "Bạn không có quyền thực hiện chức năng này";
    }

    private final JsonMapper json;

    public ErrorResponse(JsonMapper json) { this.json = json; }

    public void write(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getOutputStream().write(json.writeValueAsBytes(Map.of("error", message)));
    }
}
