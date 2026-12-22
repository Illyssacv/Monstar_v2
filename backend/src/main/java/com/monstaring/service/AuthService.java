package com.monstaring.service;

import com.monstaring.dao.EmployeeDao;
import com.monstaring.db.Database;
import com.monstaring.dto.LoginRequest;
import com.monstaring.dto.LoginResponse;
import com.monstaring.http.ApiException;
import com.monstaring.model.Employee;
import com.monstaring.security.PasswordHasher;
import com.monstaring.security.Session;
import com.monstaring.security.SessionStore;

import org.springframework.stereotype.Service;

import java.sql.SQLException;

@Service
public class AuthService {

    private final Database db;
    private final EmployeeDao employeeDao;
    private final SessionStore sessions;

    public AuthService(Database db, EmployeeDao employeeDao, SessionStore sessions) {
        this.db = db;
        this.employeeDao = employeeDao;
        this.sessions = sessions;
    }

    public LoginResponse login(LoginRequest req) throws SQLException {
        String username = Validate.required(req.username(), "Tên đăng nhập");
        String password = Validate.required(req.password(), "Mật khẩu");

        Employee e = db.run(c -> employeeDao.findByUsername(c, username))
                .orElseThrow(() -> ApiException.unauthorized("Sai tên đăng nhập hoặc mật khẩu"));

        if (!PasswordHasher.verify(e.passwordHash(), password)) {
            throw ApiException.unauthorized("Sai tên đăng nhập hoặc mật khẩu");
        }
        if (!"ACTIVE".equals(e.status())) {
            throw ApiException.forbidden("Tài khoản đã bị khóa");
        }

        Session s = sessions.create(e.id(), e.username(), e.fullName(), e.role());
        return new LoginResponse(s.token(), s.employeeId(), s.username(), s.fullName(), s.role());
    }

    public void logout(String token) {
        sessions.remove(token);
    }
}
