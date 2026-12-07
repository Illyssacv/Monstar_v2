package com.monstaring.handler;

import com.monstaring.dto.LoginRequest;
import com.monstaring.http.Router;
import com.monstaring.model.Role;
import com.monstaring.service.AuthService;

import java.util.Map;

/**
 * POST /api/auth/login   (công khai)
 * POST /api/auth/logout
 * GET  /api/auth/me
 */
public class AuthHandler {

    private final AuthService service;

    public AuthHandler(AuthService service) { this.service = service; }

    /**
     * Đăng ký các endpoint xác thực vào {@link Router}:
     * {@code POST /api/auth/login} (công khai), {@code POST /api/auth/logout}, {@code GET /api/auth/me}.
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        r.publicPost("/api/auth/login", ctx -> ctx.ok(service.login(ctx.body(LoginRequest.class))));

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
