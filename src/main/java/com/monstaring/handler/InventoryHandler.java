package com.monstaring.handler;

import com.monstaring.dto.InventoryRequest;
import com.monstaring.http.Router;
import com.monstaring.model.Role;
import com.monstaring.service.InventoryService;

/** UC-08 Inventory Stock Management – từ ASSISTANT trở lên. */
public class InventoryHandler {

    private final InventoryService service;

    public InventoryHandler(InventoryService service) { this.service = service; }

    public void register(Router r) {
        r.post("/api/inventory/adjust", Role.ASSISTANT, ctx ->
                ctx.ok(service.adjust(ctx.body(InventoryRequest.class), ctx.session().employeeId())));
        r.get("/api/inventory/transactions", Role.ASSISTANT, ctx -> ctx.ok(service.history(ctx.queryInt("productId"))));
    }
}
