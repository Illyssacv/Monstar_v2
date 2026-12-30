package com.monstaring.controller;

import com.monstaring.dto.LoginRequest;
import com.monstaring.dto.LoginResponse;
import com.monstaring.dto.PasswordRequest;
import com.monstaring.http.RateLimits;
import com.monstaring.security.Session;
import com.monstaring.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Đăng nhập (công khai), đăng xuất, xem tài khoản hiện tại. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;
    private final RateLimits limits;

    public AuthController(AuthService service, RateLimits limits) {
        this.service = service;
        this.limits = limits;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest body, HttpServletRequest request) throws Exception {
        return limits.countFailedLogin(request, () -> service.login(body, limits.clientIp(request)));
    }

    /** Sai mật khẩu hiện tại cũng bị tính như đăng nhập sai, để không dò được bằng một phiên bị lộ. */
    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@RequestBody PasswordRequest body, @AuthenticationPrincipal Session session,
                               HttpServletRequest request) throws Exception {
        limits.countFailedLogin(request, () -> {
            service.changePassword(body, session);
            return null;
        });
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal Session session) {
        service.logout(session.token());
    }

    @GetMapping("/me")
    public Map<String, Object> me(@AuthenticationPrincipal Session s) {
        return Map.of("employeeId", s.employeeId(), "username", s.username(), "fullName", s.fullName(), "role", s.role(),
                "mustChangePassword", s.mustChangePassword());
    }
}
