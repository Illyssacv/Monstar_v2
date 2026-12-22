package com.monstaring.handler;

import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.Router;
import com.monstaring.model.Role;
import com.monstaring.service.ShopService;

/** Web bán hàng cho khách (công khai) + danh sách đơn online cho nhân viên. */
public class ShopHandler {

    private final ShopService service;

    public ShopHandler(ShopService service) { this.service = service; }

    /**
     * Đăng ký các endpoint công khai {@code /api/shop/*} và {@code GET /api/online-orders[/{id}]} (CASHIER+).
     * Nhân viên hoàn tất / hủy đơn online bằng {@code PUT /api/orders/{id}/status} như hóa đơn thường.
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        r.publicGet("/api/shop/products", ctx -> ctx.ok(service.products()));
        r.publicPost("/api/shop/orders", ctx -> ctx.created(service.placeOrder(ctx.body(ShopOrderRequest.class))));
        r.publicGet("/api/shop/orders/{token}", ctx -> ctx.ok(service.track(ctx.pathParam("token"))));
        r.publicPost("/api/shop/orders/{token}/cancel", ctx -> ctx.ok(service.cancel(ctx.pathParam("token"))));

        // GET /api/online-orders?status=PENDING
        r.get("/api/online-orders", Role.CASHIER, ctx -> ctx.ok(service.list(ctx.query("status"))));
        r.get("/api/online-orders/{id}", Role.CASHIER, ctx -> ctx.ok(service.get(ctx.pathInt("id"))));
    }
}
