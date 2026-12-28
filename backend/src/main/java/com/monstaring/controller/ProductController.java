package com.monstaring.controller;

import com.monstaring.dto.ProductRequest;
import com.monstaring.model.Product;
import com.monstaring.service.ProductService;
import com.monstaring.security.Session;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import java.sql.SQLException;
import java.util.List;

/** UC-09 tra cứu (mọi nhân viên) + UC-02 quản lý sản phẩm (MANAGER). */
@RestController
@RequestMapping("/api/products")
@PreAuthorize("hasRole('ASSISTANT')")
public class ProductController {

    private final ProductService service;

    public ProductController(ProductService service) { this.service = service; }

    /** GET /api/products?q=royal&categoryId=1 */
    @GetMapping
    public List<Product> search(@RequestParam(required = false) String q,
                                @RequestParam(required = false) Integer categoryId) throws SQLException {
        return service.search(q, categoryId);
    }

    /** Sản phẩm đã xuống tới mức cảnh báo riêng của nó. */
    @GetMapping("/low-stock")
    public List<Product> lowStock() throws SQLException {
        return service.lowStock();
    }

    @GetMapping("/barcode/{code}")
    public Product byBarcode(@PathVariable String code) throws SQLException {
        return service.getByBarcode(code);
    }

    @GetMapping("/{id}")
    public Product get(@PathVariable int id) throws SQLException {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    public Product create(@RequestBody ProductRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return service.create(body, session.employeeId());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public Product update(@PathVariable int id, @RequestBody ProductRequest body) throws SQLException {
        return service.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('MANAGER')")
    public void delete(@PathVariable int id) throws SQLException {
        service.delete(id);
    }
}
