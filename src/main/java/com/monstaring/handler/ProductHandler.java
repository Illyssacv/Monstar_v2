package com.monstaring.handler;

import com.monstaring.dto.ProductRequest;
import com.monstaring.http.Router;
import com.monstaring.model.Role;
import com.monstaring.service.ProductService;

/** UC-09 tra cứu (mọi nhân viên) + UC-02 quản lý sản phẩm (MANAGER). */
public class ProductHandler {

    private final ProductService service;

    public ProductHandler(ProductService service) { this.service = service; }

    /**
     * Đăng ký các endpoint sản phẩm (UC-02 & UC-09):
     * {@code GET /api/products}, {@code /low-stock}, {@code /barcode/{code}}, {@code /{id}} (ASSISTANT+);
     * {@code POST/PUT/DELETE /api/products[/{id}]} (MANAGER).
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        // GET /api/products?q=royal&categoryId=1
        r.get("/api/products", Role.ASSISTANT, ctx -> ctx.ok(service.search(ctx.query("q"), ctx.queryInt("categoryId"))));
        // GET /api/products/low-stock?threshold=10  (khai báo trước /{id})
        r.get("/api/products/low-stock", Role.ASSISTANT, ctx -> {
            Integer t = ctx.queryInt("threshold");
            ctx.ok(service.lowStock(t == null ? 10 : t));
        });
        r.get("/api/products/barcode/{code}", Role.ASSISTANT, ctx -> ctx.ok(service.getByBarcode(ctx.pathParam("code"))));
        r.get("/api/products/{id}", Role.ASSISTANT, ctx -> ctx.ok(service.get(ctx.pathInt("id"))));

        r.post("/api/products", Role.MANAGER, ctx -> ctx.created(service.create(ctx.body(ProductRequest.class))));
        r.put("/api/products/{id}", Role.MANAGER, ctx ->
                ctx.ok(service.update(ctx.pathInt("id"), ctx.body(ProductRequest.class))));
        r.delete("/api/products/{id}", Role.MANAGER, ctx -> {
            service.delete(ctx.pathInt("id"));
            ctx.noContent();
        });
    }
}
