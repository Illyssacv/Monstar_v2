package com.monstaring.controller;

import com.monstaring.model.Voucher;
import com.monstaring.service.VoucherService;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;
import java.util.List;

/** Mã khuyến mãi: MANAGER quản lý, CASHIER kiểm tra mã khi bán. */
@RestController
@RequestMapping("/api/vouchers")
@PreAuthorize("hasRole('MANAGER')")
public class VoucherController {

    private final VoucherService service;

    public VoucherController(VoucherService service) { this.service = service; }

    @GetMapping
    public List<Voucher> list() throws SQLException {
        return service.list();
    }

    /** Mã còn dùng được không, và giảm bao nhiêu. */
    @GetMapping("/check")
    @PreAuthorize("hasRole('CASHIER')")
    public Voucher check(@RequestParam(required = false) String code, @RequestParam(required = false) Integer customerId) throws SQLException {
        return service.check(code, customerId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Voucher create(@RequestBody Voucher body) throws SQLException {
        return service.create(body);
    }

    @PutMapping("/{id}")
    public Voucher update(@PathVariable int id, @RequestBody Voucher body) throws SQLException {
        return service.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable int id) throws SQLException {
        service.delete(id);
    }
}
