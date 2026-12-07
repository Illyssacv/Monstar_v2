package com.monstaring.handler;

import com.monstaring.http.Router;
import com.monstaring.model.Customer;
import com.monstaring.model.Role;
import com.monstaring.service.CustomerService;

/** UC-06 Customer Management – CASHIER trở lên. */
public class CustomerHandler {

    private final CustomerService service;

    public CustomerHandler(CustomerService service) { this.service = service; }

    /**
     * Đăng ký các endpoint quản lý khách hàng (UC-06, quyền CASHIER+):
     * {@code GET/POST /api/customers} và {@code GET/PUT/DELETE /api/customers/{id}}.
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        r.get("/api/customers", Role.CASHIER, ctx -> ctx.ok(service.search(ctx.query("q"))));
        r.get("/api/customers/{id}", Role.CASHIER, ctx -> ctx.ok(service.get(ctx.pathInt("id"))));
        r.post("/api/customers", Role.CASHIER, ctx -> ctx.created(service.create(ctx.body(Customer.class))));
        r.put("/api/customers/{id}", Role.CASHIER, ctx ->
                ctx.ok(service.update(ctx.pathInt("id"), ctx.body(Customer.class))));
        r.delete("/api/customers/{id}", Role.CASHIER, ctx -> {
            service.delete(ctx.pathInt("id"));
            ctx.noContent();
        });
    }
}
