package com.monstaring.handler;

import com.monstaring.dto.EmployeeRequest;
import com.monstaring.http.Router;
import com.monstaring.model.Role;
import com.monstaring.service.EmployeeService;

/** UC-04 Staff Management – chỉ MANAGER. */
public class EmployeeHandler {

    private final EmployeeService service;

    public EmployeeHandler(EmployeeService service) { this.service = service; }

    /**
     * Đăng ký các endpoint quản lý nhân viên (UC-04, chỉ MANAGER):
     * {@code GET/POST /api/employees} và {@code GET/PUT/DELETE /api/employees/{id}}.
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        r.get("/api/employees", Role.MANAGER, ctx ->
                ctx.ok(service.list(ctx.query("q"), "true".equals(ctx.query("all")))));
        r.get("/api/employees/{id}", Role.MANAGER, ctx -> ctx.ok(service.get(ctx.pathInt("id"))));
        r.post("/api/employees", Role.MANAGER, ctx -> ctx.created(service.create(ctx.body(EmployeeRequest.class))));
        r.put("/api/employees/{id}", Role.MANAGER, ctx ->
                ctx.ok(service.update(ctx.pathInt("id"), ctx.body(EmployeeRequest.class), ctx.session())));
        r.delete("/api/employees/{id}", Role.MANAGER, ctx -> {
            service.deactivate(ctx.pathInt("id"), ctx.session().employeeId());
            ctx.noContent();
        });
    }
}
