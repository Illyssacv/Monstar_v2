package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;
import com.monstaring.application.port.*;
import com.monstaring.application.dto.EmployeeRequest;
import com.monstaring.domain.model.Employee;
import com.monstaring.domain.model.Role;
import com.monstaring.application.auth.SessionStore;
import com.monstaring.application.util.HashUtil;

import java.util.List;

/** UC-04 Staff Management (Manager). */
public class EmployeeService {

    private final PasswordHasher hasher;
    private final EmployeeRepository repo;
    private final SessionStore sessions;

    public EmployeeService(EmployeeRepository repo, SessionStore sessions, PasswordHasher hasher) {
        this.hasher = hasher;
        this.repo = repo;
        this.sessions = sessions;
    }

    public List<Employee> list(String keyword, boolean includeInactive) {
        return repo.findAll(keyword, includeInactive);
    }

    public Employee get(int id) {
        return repo.findById(id)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy nhân viên #" + id));
    }

    public Employee create(EmployeeRequest r) {
        String fullName = Validate.required(r.fullName(), "Họ tên");
        String username = Validate.required(r.username(), "Tên đăng nhập");
        String password = Validate.required(r.password(), "Mật khẩu");
        if (password.length() < 6) throw BusinessException.badRequest("Mật khẩu tối thiểu 6 ký tự");
        Validate.required(r.role(), "Vai trò");
        String phone = Validate.phone(r.phone(), false);
        String cardCode = Validate.trimToNull(r.cardCode());

        int id = repo.insert(fullName, username, hasher.hash(password), r.role(),
                phone, Validate.trimToNull(r.email()), cardCode == null ? null : HashUtil.sha256(cardCode));
        return get(id);
    }

    /**
     * Tạo tài khoản admin (vai trò MANAGER – quyền cao nhất) nếu chưa có tài khoản tên {@code username}.
     * Gọi mỗi lần khởi động để luôn có ít nhất một tài khoản quản trị đăng nhập được.
     *
     * @return true nếu vừa tạo mới
     */
    public boolean ensureDefaultAdmin(String username, String password) {
        if (repo.findByUsername(username).isPresent()) return false;
        repo.insert("Quản trị viên", username, hasher.hash(password), Role.MANAGER, null, null, null);
        return true;
    }

    public Employee update(int id, EmployeeRequest r) {
        get(id); // 404 nếu không có
        String fullName = Validate.required(r.fullName(), "Họ tên");
        Validate.required(r.role(), "Vai trò");
        String status = r.status() == null ? "ACTIVE" : Validate.oneOf(r.status(), "Trạng thái", "ACTIVE", "INACTIVE");
        String newPassword = Validate.trimToNull(r.password());
        if (newPassword != null && newPassword.length() < 6) throw BusinessException.badRequest("Mật khẩu tối thiểu 6 ký tự");
        String cardCode = Validate.trimToNull(r.cardCode());

        repo.update(id, fullName, r.role(), Validate.phone(r.phone(), false),
                Validate.trimToNull(r.email()), status,
                newPassword == null ? null : hasher.hash(newPassword),
                cardCode == null ? null : HashUtil.sha256(cardCode));
        if ("INACTIVE".equals(status)) sessions.removeByEmployee(id);
        return get(id);
    }

    public void deactivate(int id, int currentEmployeeId) {
        if (id == currentEmployeeId) throw BusinessException.badRequest("Không thể tự khóa tài khoản của chính mình");
        if (!repo.deactivate(id)) throw BusinessException.notFound("Không tìm thấy nhân viên #" + id);
        sessions.removeByEmployee(id);
    }
}
