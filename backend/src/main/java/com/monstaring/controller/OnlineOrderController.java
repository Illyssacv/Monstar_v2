package com.monstaring.controller;

import com.monstaring.dto.UpdateRequest;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.Shipment;
import com.monstaring.security.Session;
import com.monstaring.service.CarrierSync;
import com.monstaring.service.ShopService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

/** Đơn khách đặt trên web, cho nhân viên. Hoàn tất / hủy bằng PUT /api/orders/{id}/status như hóa đơn thường. */
@RestController
@RequestMapping("/api/online-orders")
@PreAuthorize("hasRole('CASHIER')")
public class OnlineOrderController {

    private final ShopService service;
    private final CarrierSync carriers;

    public OnlineOrderController(ShopService service, CarrierSync carriers) {
        this.service = service;
        this.carriers = carriers;
    }

    /** GET /api/online-orders?status=PENDING. status=OPEN: mọi đơn chưa xong */
    @GetMapping
    public List<OnlineOrder> list(@RequestParam(required = false) String status) throws SQLException {
        return service.list(status);
    }

    @GetMapping("/{id}")
    public OnlineOrder get(@PathVariable int id) throws SQLException {
        return service.get(id);
    }

    @PutMapping("/{id}/shipment")
    public OnlineOrder updateShipment(@PathVariable int id, @RequestBody Shipment body) throws SQLException {
        return service.updateShipment(id, body);
    }

    @PostMapping("/{id}/updates")
    @ResponseStatus(HttpStatus.CREATED)
    public OnlineOrder addUpdate(@PathVariable int id, @RequestBody UpdateRequest body,
                                 @AuthenticationPrincipal Session session) throws SQLException {
        return service.addUpdate(id, body.message(), session.employeeId());
    }

    /** Hỏi hãng vận chuyển ngay, không đợi lần tự kiểm tra kế tiếp. */
    @PostMapping("/{id}/shipment/refresh")
    public OnlineOrder refreshShipment(@PathVariable int id) throws SQLException {
        return carriers.refresh(id);
    }
}
