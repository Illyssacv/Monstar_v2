package com.monstaring.handler;

import com.monstaring.http.Router;
import com.monstaring.model.Category;
import com.monstaring.model.Role;
import com.monstaring.service.CategoryService;

/** UC-03: xem = mọi nhân viên; thêm/sửa/xóa = MANAGER. */
public class CategoryHandler {

    private final CategoryService service;

    public CategoryHandler(CategoryService service) { this.service = service; }

    /**
     * Đăng ký các endpoint danh mục sản phẩm (UC-03):
     * {@code GET /api/categories} (ASSISTANT+); {@code POST/PUT/DELETE /api/categories[/{id}]} (MANAGER).
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        r.get("/api/categories", Role.ASSISTANT, ctx -> ctx.ok(service.list()));
        r.post("/api/categories", Role.MANAGER, ctx -> ctx.created(service.create(ctx.body(Category.class))));
        r.put("/api/categories/{id}", Role.MANAGER, ctx ->
                ctx.ok(service.update(ctx.pathInt("id"), ctx.body(Category.class))));
        r.delete("/api/categories/{id}", Role.MANAGER, ctx -> {
            service.delete(ctx.pathInt("id"));
            ctx.noContent();
        });
    }
}
