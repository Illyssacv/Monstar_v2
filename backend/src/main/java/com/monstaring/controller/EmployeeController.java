package com.monstaring.controller;

import com.monstaring.dto.EmployeeRequest;
import com.monstaring.model.Employee;
import com.monstaring.security.Session;
import com.monstaring.service.EmployeeService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;

/** UC-04 Staff Management – chỉ MANAGER. */
@RestController
@RequestMapping("/api/employees")
@PreAuthorize("hasRole('MANAGER')")
public class EmployeeController {

    private final EmployeeService service;

    public EmployeeController(EmployeeService service) { this.service = service; }

    /** GET /api/employees?q=lan&all=true (all: gồm cả tài khoản đã khóa) */
    @GetMapping
    public List<Employee> list(@RequestParam(required = false) String q,
                               @RequestParam(defaultValue = "false") String all) throws SQLException {
        return service.list(q, "true".equals(all));
    }

    @GetMapping("/{id}")
    public Employee get(@PathVariable int id) throws SQLException {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Employee create(@RequestBody EmployeeRequest body) throws SQLException {
        return service.create(body);
    }

    @PutMapping("/{id}")
    public Employee update(@PathVariable int id, @RequestBody EmployeeRequest body,
                           @AuthenticationPrincipal Session session) throws SQLException {
        return service.update(id, body, session);
    }

    /** "Xóa" nhân viên là khóa tài khoản, để giữ lịch sử hóa đơn và chấm công. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable int id, @AuthenticationPrincipal Session session) throws SQLException {
        service.deactivate(id, session.employeeId());
    }
}
