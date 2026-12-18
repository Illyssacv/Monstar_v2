package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;
import com.monstaring.application.port.*;
import com.monstaring.application.dto.LoginRequest;
import com.monstaring.application.dto.LoginResponse;
import com.monstaring.domain.model.Employee;
import com.monstaring.application.auth.Session;
import com.monstaring.application.auth.SessionStore;

public class AuthService {

    private final PasswordHasher hasher;
    private final EmployeeRepository employeeRepo;
    private final SessionStore sessions;

    public AuthService(EmployeeRepository employeeRepo, SessionStore sessions, PasswordHasher hasher) {
        this.hasher = hasher;
        this.employeeRepo = employeeRepo;
        this.sessions = sessions;
    }

    public LoginResponse login(LoginRequest req) {
        String username = Validate.required(req.username(), "Tên đăng nhập");
        String password = Validate.required(req.password(), "Mật khẩu");

        Employee e = employeeRepo.findByUsername(username)
                .orElseThrow(() -> BusinessException.unauthorized("Sai tên đăng nhập hoặc mật khẩu"));

        if (!hasher.verify(e.passwordHash(), password)) {
            throw BusinessException.unauthorized("Sai tên đăng nhập hoặc mật khẩu");
        }
        if (!"ACTIVE".equals(e.status())) {
            throw BusinessException.forbidden("Tài khoản đã bị khóa");
        }

        Session s = sessions.create(e.id(), e.username(), e.fullName(), e.role());
        return new LoginResponse(s.token(), s.employeeId(), s.username(), s.fullName(), s.role());
    }

    public void logout(String token) {
        sessions.remove(token);
    }
}
