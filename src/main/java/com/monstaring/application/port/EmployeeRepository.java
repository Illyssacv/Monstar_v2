package com.monstaring.application.port;

import com.monstaring.domain.model.Employee;
import com.monstaring.domain.model.Role;
import java.util.List;
import java.util.Optional;

/** Cổng truy cập dữ liệu; hiện thực: infrastructure.persistence.JdbcEmployeeRepository. */
public interface EmployeeRepository {

    Optional<Employee> findByUsername(String username);
    Optional<Employee> findById(int id);
    Optional<Employee> findByBarcodeHash(String hash);
    List<Employee> findAll(String keyword, boolean includeInactive);
    int insert(String fullName, String username, String passwordHash, Role role, String phone, String email, String barcodeHash);
    boolean update(int id, String fullName, Role role, String phone, String email, String status, String passwordHash, String barcodeHash);
    boolean deactivate(int id);
}
