package com.monstaring.handler;

import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.Handler;
import com.monstaring.http.Router;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.Role;
import com.monstaring.security.RateLimiter;
import com.monstaring.service.ShopService;

/** Web bán hàng cho khách (công khai) + danh sách đơn online cho nhân viên. */
public class ShopHandler {

    private final ShopService service;
    private final RateLimiter requests;
    private final RateLimiter orders;

    /**
     * @param requests giới hạn chung cho mọi endpoint công khai
     * @param orders   giới hạn riêng số đơn đặt được, vì mỗi đơn chờ đều giữ hàng
     */
    public ShopHandler(ShopService service, RateLimiter requests, RateLimiter orders) {
        this.service = service;
        this.requests = requests;
        this.orders = orders;
    }

    /**
     * Đăng ký các endpoint công khai {@code /api/shop/*} và {@code GET /api/online-orders[/{id}]} (CASHIER+).
     * Nhân viên hoàn tất / hủy đơn online bằng {@code PUT /api/orders/{id}/status} như hóa đơn thường.
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        r.publicGet("/api/shop/products", limited(ctx -> ctx.ok(service.products())));
        r.publicPost("/api/shop/orders", limited(ctx -> {
            ShopOrderRequest body = ctx.body(ShopOrderRequest.class);
            ctx.acquire(orders);
            OnlineOrder order = null;
            try {
                order = service.placeOrder(body);
            } finally {
                if (order == null) ctx.release(orders);   // hết hàng, giá đổi, nhập sai: chưa có đơn nên không tính
            }
            ctx.created(order);
        }));
        r.publicGet("/api/shop/orders/{token}", limited(ctx -> ctx.ok(service.track(ctx.pathParam("token")))));
        r.publicPost("/api/shop/orders/{token}/cancel", limited(ctx -> ctx.ok(service.cancel(ctx.pathParam("token")))));

        // GET /api/online-orders?status=PENDING
        r.get("/api/online-orders", Role.CASHIER, ctx -> ctx.ok(service.list(ctx.query("status"))));
        r.get("/api/online-orders/{id}", Role.CASHIER, ctx -> ctx.ok(service.get(ctx.pathInt("id"))));
    }

    private Handler limited(Handler h) {
        return ctx -> {
            ctx.acquire(requests);
            h.handle(ctx);
        };
    }
}
