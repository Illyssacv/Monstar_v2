package com.monstaring.controller;

import com.monstaring.model.Supplier;
import com.monstaring.service.SupplierService;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;
import java.util.List;

/** Nhà cung cấp: ai nhập hàng cũng xem được, MANAGER quản lý. */
@RestController
@RequestMapping("/api/suppliers")
@PreAuthorize("hasRole('MANAGER')")
public class SupplierController {

    private final SupplierService service;

    public SupplierController(SupplierService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasRole('ASSISTANT')")
    public List<Supplier> list() throws SQLException {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Supplier create(@RequestBody Supplier body) throws SQLException {
        return service.create(body);
    }

    @PutMapping("/{id}")
    public Supplier update(@PathVariable int id, @RequestBody Supplier body) throws SQLException {
        return service.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable int id) throws SQLException {
        service.delete(id);
    }
}
