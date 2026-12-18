package com.monstaring;

import com.monstaring.config.AppConfig;
import com.monstaring.dao.*;
import com.monstaring.db.Database;
import com.monstaring.dto.LoginResponse;
import com.monstaring.model.Role;
import com.monstaring.security.SessionStore;
import com.monstaring.service.*;

import java.time.Duration;

/**
 * Kết nối MySQL và ráp DAO → Service (thay cho HTTP server cũ). UI gọi thẳng các service này.
 * Giữ luôn người dùng đang đăng nhập.
 */
public final class Services {

    public final AuthService auth;
    public final EmployeeService employees;
    public final CategoryService categories;
    public final ProductService products;
    public final InventoryService inventory;
    public final CustomerService customers;
    public final OrderService orders;
    public final AttendanceService attendance;
    public final ScheduleService schedules;
    public final ReportService reports;

    private LoginResponse user;

    public Services(AppConfig config) {
        Database.init(config);
        SessionStore sessions = new SessionStore(Duration.ofMinutes(config.getInt("session.timeout-minutes")));

        EmployeeDao employeeDao = new EmployeeDao();
        CategoryDao categoryDao = new CategoryDao();
        ProductDao productDao = new ProductDao();
        CustomerDao customerDao = new CustomerDao();
        InventoryDao inventoryDao = new InventoryDao();

        auth = new AuthService(employeeDao, sessions);
        employees = new EmployeeService(employeeDao, sessions);
        categories = new CategoryService(categoryDao);
        products = new ProductService(productDao, categoryDao);
        inventory = new InventoryService(productDao, inventoryDao);
        customers = new CustomerService(customerDao);
        orders = new OrderService(new OrderDao(), productDao, customerDao, inventoryDao);
        attendance = new AttendanceService(new AttendanceDao(), employeeDao);
        schedules = new ScheduleService(new ScheduleDao());
        reports = new ReportService(new ReportDao());
    }

    public LoginResponse user() { return user; }

    public void setUser(LoginResponse user) { this.user = user; }

    /** Quyền theo thứ bậc MANAGER ⊇ CASHIER ⊇ ASSISTANT. */
    public boolean can(Role minRole) {
        return user != null && user.role().atLeast(minRole);
    }

    public void logout() {
        if (user != null) auth.logout(user.token());
        user = null;
    }

    public static String roleLabel(Role role) {
        if (role == null) return "";
        return switch (role) {
            case MANAGER -> "Quản lý";
            case CASHIER -> "Thu ngân";
            case ASSISTANT -> "Phụ việc";
        };
    }
}
