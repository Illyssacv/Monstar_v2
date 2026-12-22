package com.monstaring.handler;

import com.monstaring.dto.LoginRequest;
import com.monstaring.dto.LoginResponse;
import com.monstaring.http.ApiException;
import com.monstaring.http.Router;
import com.monstaring.model.Role;
import com.monstaring.security.RateLimiter;
import com.monstaring.service.AuthService;

import java.util.Map;

/**
 * POST /api/auth/login   (công khai)
 * POST /api/auth/logout
 * GET  /api/auth/me
 */
public class AuthHandler {

    private final AuthService service;
    private final RateLimiter failedLogins;

    public AuthHandler(AuthService service, RateLimiter failedLogins) {
        this.service = service;
        this.failedLogins = failedLogins;
    }

    /**
     * Đăng ký các endpoint xác thực vào {@link Router}:
     * {@code POST /api/auth/login} (công khai), {@code POST /api/auth/logout}, {@code GET /api/auth/me}.
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        r.publicPost("/api/auth/login", ctx -> {
            LoginRequest body = ctx.body(LoginRequest.class);
            ctx.acquire(failedLogins);      // tính trước khi kiểm tra mật khẩu để gửi dồn cùng lúc cũng không lọt
            boolean rejected = false;
            LoginResponse response;
            try {
                response = service.login(body);
            } catch (ApiException e) {
                rejected = true;
                throw e;
            } finally {
                if (!rejected) ctx.release(failedLogins);   // đăng nhập đúng, hoặc lỗi do máy chủ
            }
            ctx.ok(response);
        });

        r.post("/api/auth/logout", Role.ASSISTANT, ctx -> {
            service.logout(ctx.session().token());
            ctx.noContent();
        });

        r.get("/api/auth/me", Role.ASSISTANT, ctx -> {
            var s = ctx.session();
            ctx.ok(Map.of("employeeId", s.employeeId(), "username", s.username(),
                    "fullName", s.fullName(), "role", s.role()));
        });
    }
}
