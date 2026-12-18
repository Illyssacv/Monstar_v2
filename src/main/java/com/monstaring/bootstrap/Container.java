package com.monstaring.bootstrap;

import com.monstaring.application.AppServices;
import com.monstaring.application.auth.SessionStore;
import com.monstaring.application.port.*;
import com.monstaring.application.service.*;
import com.monstaring.infrastructure.config.AppConfig;
import com.monstaring.infrastructure.persistence.*;
import com.monstaring.infrastructure.security.Argon2PasswordHasher;

import java.time.Duration;

/**
 * Composition root: nơi DUY NHẤT biết cả hạ tầng (MySQL, Argon2) lẫn use case.
 * Tạo repository → service → {@link AppServices}, rồi bảo đảm có tài khoản admin mặc định.
 */
public final class Container implements AutoCloseable {

    private final Jdbc jdbc;
    private final AppServices services;

    public Container(AppConfig config) {
        jdbc = new Jdbc(config);
        PasswordHasher hasher = new Argon2PasswordHasher();
        SessionStore sessions = new SessionStore(Duration.ofMinutes(config.getInt("session.timeout-minutes")));

        EmployeeRepository employeeRepo = new JdbcEmployeeRepository(jdbc);
        CategoryRepository categoryRepo = new JdbcCategoryRepository(jdbc);
        ProductRepository productRepo = new JdbcProductRepository(jdbc);
        CustomerRepository customerRepo = new JdbcCustomerRepository(jdbc);
        InventoryRepository inventoryRepo = new JdbcInventoryRepository(jdbc);

        EmployeeService employees = new EmployeeService(employeeRepo, sessions, hasher);
        services = new AppServices(
                new AuthService(employeeRepo, sessions, hasher),
                employees,
                new CategoryService(categoryRepo, jdbc),
                new ProductService(productRepo, categoryRepo),
                new InventoryService(productRepo, inventoryRepo, jdbc),
                new CustomerService(customerRepo),
                new OrderService(new JdbcOrderRepository(jdbc), productRepo, customerRepo, inventoryRepo, jdbc),
                new AttendanceService(new JdbcAttendanceRepository(jdbc), employeeRepo, jdbc),
                new ScheduleService(new JdbcScheduleRepository(jdbc)),
                new ReportService(new JdbcReportRepository(jdbc), jdbc));

        if (employees.ensureDefaultAdmin(config.getOrDefault("admin.username", "admin"),
                config.getOrDefault("admin.password", "admin123"))) {
            System.out.println("Đã tạo tài khoản admin mặc định: " + config.getOrDefault("admin.username", "admin"));
        }
    }

    public AppServices services() {
        return services;
    }

    @Override
    public void close() {
        jdbc.close();
    }
}
