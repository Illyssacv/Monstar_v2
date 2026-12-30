package com.monstaring.service;

import com.monstaring.dao.EmployeeDao;
import com.monstaring.db.Database;
import com.monstaring.dto.EmployeeRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Department;
import com.monstaring.model.Employee;
import com.monstaring.model.Role;
import com.monstaring.security.PasswordHasher;
import com.monstaring.security.PasswordRules;
import com.monstaring.security.Session;
import com.monstaring.security.SessionStore;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** UC-04 Staff Management (Manager). */
@Service
public class EmployeeService {

    private final Database db;
    private final EmployeeDao dao;
    private final SessionStore sessions;
    private final Audit audit;

    public EmployeeService(Database db, EmployeeDao dao, SessionStore sessions, Audit audit) {
        this.db = db;
        this.dao = dao;
        this.sessions = sessions;
        this.audit = audit;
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
        String password = PasswordRules.check(Validate.required(r.password(), "Mật khẩu"), username);
        Validate.required(r.role(), "Vai trò");
        String phone = Validate.phone(r.phone(), false);
        String email = Validate.email(r.email());

        int id = db.tx(c -> {
            int newId = dao.insert(c, fullName, username, PasswordHasher.hash(password), r.role(),
                    phone, email, clean(r.departments(), List.of()));
            audit.record(c, "Thêm nhân viên", username, "vai trò " + r.role().label());
            return newId;
        });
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
        if (newPassword != null) PasswordRules.check(newPassword, old.username());
        String email = Validate.email(r.email());

        List<Department> departments = clean(r.departments(), old.departments());

        List<String> changes = new ArrayList<>();
        if (r.role() != old.role()) changes.add("vai trò " + old.role().label() + " → " + r.role().label());
        if (!status.equals(old.status())) changes.add("INACTIVE".equals(status) ? "khóa tài khoản" : "mở khóa tài khoản");
        if (newPassword != null) changes.add("đặt lại mật khẩu");
        if (!Objects.equals(email, old.email())) changes.add("đổi email nhận mã vào ca");
        if (!departments.equals(old.departments())) changes.add("bộ phận " + labels(old.departments()) + " → " + labels(departments));
        if (!fullName.equals(old.fullName())) changes.add("họ tên " + old.fullName() + " → " + fullName);

        db.tx(c -> {
            dao.update(c, id, fullName, r.role(), Validate.phone(r.phone(), false),
                    email, status,
                    newPassword == null ? null : PasswordHasher.hash(newPassword),
                    id != current.employeeId(), departments);    // quản lý đặt hộ thì chỉ là mật khẩu tạm
            if (!changes.isEmpty()) audit.record(c, "Sửa nhân viên", old.username(), String.join(", ", changes));
            return null;
        });
        // Quyền nằm trong phiên đăng nhập, nên đổi quyền / mật khẩu / khóa thì phải đăng nhập lại
        if ("INACTIVE".equals(status) || r.role() != old.role() || newPassword != null) {
            sessions.removeByEmployeeExcept(id, current.token());
        }
        return get(id);
    }

    /** Bỏ trùng và xếp theo thứ tự cố định; null là giữ {@code current}. */
    private static List<Department> clean(List<Department> departments, List<Department> current) {
        return departments == null ? current : departments.stream().filter(Objects::nonNull).distinct().sorted().toList();
    }

    private static String labels(List<Department> departments) {
        return departments.isEmpty() ? "chưa có" : departments.stream().map(Department::label).collect(Collectors.joining(", "));
    }

    public void deactivate(int id, int currentEmployeeId) throws SQLException {
        if (id == currentEmployeeId) throw ApiException.badRequest("Không thể tự khóa tài khoản của chính mình");
        Employee e = get(id);
        db.tx(c -> {
            dao.deactivate(c, id);
            audit.record(c, "Khóa tài khoản", e.username(), null);
            return null;
        });
        sessions.removeByEmployee(id);
    }
}
