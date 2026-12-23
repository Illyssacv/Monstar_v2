package com.monstaring.controller;

import com.monstaring.model.OnlineOrder;
import com.monstaring.service.ShopService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;

/** Đơn khách đặt trên web, cho nhân viên. Hoàn tất / hủy bằng PUT /api/orders/{id}/status như hóa đơn thường. */
@RestController
@RequestMapping("/api/online-orders")
@PreAuthorize("hasRole('CASHIER')")
public class OnlineOrderController {

    private final ShopService service;

    public OnlineOrderController(ShopService service) { this.service = service; }

    /** GET /api/online-orders?status=PENDING. status=OPEN: mọi đơn chưa xong */
    @GetMapping
    public List<OnlineOrder> list(@RequestParam(required = false) String status) throws SQLException {
        return service.list(status);
    }

    @GetMapping("/{id}")
    public OnlineOrder get(@PathVariable int id) throws SQLException {
        return service.get(id);
    }
}
