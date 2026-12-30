package com.monstaring.controller;

import com.monstaring.model.PackingOrder;
import com.monstaring.security.Session;
import com.monstaring.service.PackingService;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;

/** Màn hình đóng gói. Mọi nhân viên xem được vì không có thông tin khách. */
@RestController
@RequestMapping("/api/packing")
@PreAuthorize("hasRole('ASSISTANT')")
public class PackingController {

    private final PackingService service;

    public PackingController(PackingService service) { this.service = service; }

    @GetMapping
    public List<PackingOrder> list() throws SQLException {
        return service.list();
    }

    /** Đánh dấu đã gói xong. */
    @PutMapping("/{orderId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pack(@PathVariable int orderId, @AuthenticationPrincipal Session session) throws SQLException {
        service.setPacked(orderId, true, session.employeeId());
    }

    /** Bỏ đánh dấu để gói lại. */
    @DeleteMapping("/{orderId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unpack(@PathVariable int orderId, @AuthenticationPrincipal Session session) throws SQLException {
        service.setPacked(orderId, false, session.employeeId());
    }
}
