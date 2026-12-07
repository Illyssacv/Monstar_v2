package com.monstaring.handler;

import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.StatusRequest;
import com.monstaring.http.Router;
import com.monstaring.model.Role;
import com.monstaring.service.OrderService;

import java.time.LocalDate;

/** UC-05 POS + UC-07 Invoice Management. */
public class OrderHandler {

    private final OrderService service;

    public OrderHandler(OrderService service) { this.service = service; }

    /**
     * Đăng ký các endpoint POS và hóa đơn (UC-05 & UC-07):
     * {@code POST /api/orders/checkout}, {@code GET /api/orders[/{id}]},
     * {@code PUT /api/orders/{id}/status} (CASHIER+); {@code DELETE /api/orders/{id}} (MANAGER).
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        r.post("/api/orders/checkout", Role.CASHIER, ctx ->
                ctx.created(service.checkout(ctx.body(CheckoutRequest.class), ctx.session().employeeId())));

        // GET /api/orders?from=2026-12-01&to=2026-12-07&status=PAID&q=HD
        r.get("/api/orders", Role.CASHIER, ctx -> {
            LocalDate to = ctx.queryDate("to", LocalDate.now());
            LocalDate from = ctx.queryDate("from", to.minusDays(30));
            ctx.ok(service.search(from, to, ctx.query("status"), ctx.query("q")));
        });
        r.get("/api/orders/{id}", Role.CASHIER, ctx -> ctx.ok(service.get(ctx.pathInt("id"))));
        r.put("/api/orders/{id}/status", Role.CASHIER, ctx -> ctx.ok(service.changeStatus(
                ctx.pathInt("id"), ctx.body(StatusRequest.class).status(), ctx.session().employeeId())));
        r.delete("/api/orders/{id}", Role.MANAGER, ctx -> {
            service.delete(ctx.pathInt("id"));
            ctx.noContent();
        });
    }
}
