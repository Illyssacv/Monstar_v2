package com.monstaring.service;

import com.monstaring.dao.EmployeeDao;
import com.monstaring.db.Database;
import com.monstaring.dto.EmployeeRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Employee;
import com.monstaring.model.Role;
import com.monstaring.security.PasswordHasher;
import com.monstaring.security.Session;
import com.monstaring.security.SessionStore;
import com.monstaring.util.HashUtil;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.List;

/** UC-04 Staff Management (Manager). */
@Service
public class EmployeeService {

    private final Database db;
    private final EmployeeDao dao;
    private final SessionStore sessions;

    public EmployeeService(Database db, EmployeeDao dao, SessionStore sessions) {
        this.db = db;
        this.dao = dao;
        this.sessions = sessions;
    }

    public List<Employee> list(String keyword, boolean includeInactive) throws SQLException {
        return db.run(c -> dao.findAll(c, keyword, includeInactive));
    }

    public Employee get(int id) throws SQLException {
        return db.run(c -> dao.findById(c, id))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy nhân viên #" + id));
    }

    public Employee create(EmployeeRequest r) throws SQLException {
        String fullName = Validate.required(r.fullName(), "Họ tên");
        String username = Validate.required(r.username(), "Tên đăng nhập");
        String password = Validate.required(r.password(), "Mật khẩu");
        if (password.length() < 6) throw ApiException.badRequest("Mật khẩu tối thiểu 6 ký tự");
        Validate.required(r.role(), "Vai trò");
        String phone = Validate.phone(r.phone(), false);
        String cardCode = Validate.trimToNull(r.cardCode());

        int id = db.run(c -> dao.insert(c, fullName, username, PasswordHasher.hash(password), r.role(),
                phone, Validate.trimToNull(r.email()), cardCode == null ? null : HashUtil.sha256(cardCode)));
        return get(id);
    }

    /** @param current phiên của quản lý đang thao tác */
    public Employee update(int id, EmployeeRequest r, Session current) throws SQLException {
        Employee old = get(id); // 404 nếu không có
        String fullName = Validate.required(r.fullName(), "Họ tên");
        Validate.required(r.role(), "Vai trò");
        String status = r.status() == null ? "ACTIVE" : Validate.oneOf(r.status(), "Trạng thái", "ACTIVE", "INACTIVE");
        if (id == current.employeeId() && (r.role() != Role.MANAGER || "INACTIVE".equals(status))) {
            throw ApiException.badRequest("Không thể tự khóa hoặc tự hạ quyền tài khoản của chính mình");
        }
        String newPassword = Validate.trimToNull(r.password());
        if (newPassword != null && newPassword.length() < 6) throw ApiException.badRequest("Mật khẩu tối thiểu 6 ký tự");
        String cardCode = Validate.trimToNull(r.cardCode());

        db.run(c -> dao.update(c, id, fullName, r.role(), Validate.phone(r.phone(), false),
                Validate.trimToNull(r.email()), status,
                newPassword == null ? null : PasswordHasher.hash(newPassword),
                cardCode == null ? null : HashUtil.sha256(cardCode)));
        // Quyền nằm trong phiên đăng nhập, nên đổi quyền / mật khẩu / khóa thì phải đăng nhập lại
        if ("INACTIVE".equals(status) || r.role() != old.role() || newPassword != null) {
            sessions.removeByEmployeeExcept(id, current.token());
        }
        return get(id);
    }

    public void deactivate(int id, int currentEmployeeId) throws SQLException {
        if (id == currentEmployeeId) throw ApiException.badRequest("Không thể tự khóa tài khoản của chính mình");
        if (!db.run(c -> dao.deactivate(c, id))) throw ApiException.notFound("Không tìm thấy nhân viên #" + id);
        sessions.removeByEmployee(id);
    }
}
