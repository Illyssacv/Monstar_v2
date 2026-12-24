package com.monstaring.service;

import com.monstaring.dao.EmployeeDao;
import com.monstaring.db.Database;
import com.monstaring.dto.LoginRequest;
import com.monstaring.dto.LoginResponse;
import com.monstaring.dto.PasswordRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Employee;
import com.monstaring.security.PasswordHasher;
import com.monstaring.security.PasswordRules;
import com.monstaring.security.Session;
import com.monstaring.security.SessionStore;

import org.springframework.stereotype.Service;

import java.sql.SQLException;

@Service
public class AuthService {

    private final Database db;
    private final EmployeeDao employeeDao;
    private final SessionStore sessions;
    private final Audit audit;

    public AuthService(Database db, EmployeeDao employeeDao, SessionStore sessions, Audit audit) {
        this.db = db;
        this.employeeDao = employeeDao;
        this.sessions = sessions;
        this.audit = audit;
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

        Session s = sessions.create(e.id(), e.username(), e.fullName(), e.role(), e.mustChangePassword());
        return new LoginResponse(s.token(), s.employeeId(), s.username(), s.fullName(), s.role(), s.mustChangePassword());
    }

    /** Tự đổi mật khẩu. Các phiên khác của người này bị đăng xuất, phiên đang dùng được giữ lại. */
    public void changePassword(PasswordRequest req, Session session) throws SQLException {
        String current = Validate.required(req.currentPassword(), "Mật khẩu hiện tại");
        String next = PasswordRules.check(req.newPassword(), session.username());
        db.tx(c -> {
            Employee e = employeeDao.findById(c, session.employeeId()).orElseThrow();
            if (!PasswordHasher.verify(e.passwordHash(), current)) throw ApiException.badRequest("Mật khẩu hiện tại không đúng");
            if (current.equals(next)) throw ApiException.badRequest("Mật khẩu mới phải khác mật khẩu hiện tại");
            employeeDao.updatePassword(c, e.id(), PasswordHasher.hash(next));
            audit.record(c, "Đổi mật khẩu", e.username(), null);
            return null;
        });
        sessions.passwordChanged(session.token());
        sessions.removeByEmployeeExcept(session.employeeId(), session.token());
    }

    public void logout(String token) {
        sessions.remove(token);
    }
}
