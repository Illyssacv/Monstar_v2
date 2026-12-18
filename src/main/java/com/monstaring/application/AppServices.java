package com.monstaring.application;

import com.monstaring.application.dto.LoginResponse;
import com.monstaring.application.service.*;
import com.monstaring.domain.model.Role;

/**
 * Các use case mà tầng giao diện được dùng, cộng với người dùng đang đăng nhập.
 * Không biết gì về DB hay Swing: được ráp ở tầng bootstrap.
 */
public final class AppServices {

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

    public AppServices(AuthService auth, EmployeeService employees, CategoryService categories, ProductService products,
                       InventoryService inventory, CustomerService customers, OrderService orders,
                       AttendanceService attendance, ScheduleService schedules, ReportService reports) {
        this.auth = auth;
        this.employees = employees;
        this.categories = categories;
        this.products = products;
        this.inventory = inventory;
        this.customers = customers;
        this.orders = orders;
        this.attendance = attendance;
        this.schedules = schedules;
        this.reports = reports;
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
