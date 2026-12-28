package com.monstaring.controller;

import com.monstaring.dto.BatchRequest;
import com.monstaring.dto.InventoryRequest;
import com.monstaring.dto.ReceiptRequest;
import com.monstaring.model.Batch;
import com.monstaring.model.Receipt;
import com.monstaring.model.Role;
import com.monstaring.model.InventoryTransaction;
import com.monstaring.model.Product;
import com.monstaring.security.Session;
import com.monstaring.service.InventoryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;

import java.sql.SQLException;
import java.util.List;

/** UC-08 Inventory Stock Management – từ ASSISTANT trở lên. */
@RestController
@RequestMapping("/api/inventory")
@PreAuthorize("hasRole('ASSISTANT')")
public class InventoryController {

    private final InventoryService service;

    public InventoryController(InventoryService service) { this.service = service; }

    @PostMapping("/adjust")
    public Product adjust(@RequestBody InventoryRequest body, @AuthenticationPrincipal Session session)
            throws SQLException {
        return service.adjust(body, session.employeeId());
    }

    /** Các lô còn hàng. Giá nhập chỉ quản lý xem được. */
    @GetMapping("/batches")
    public List<Batch> batches(@RequestParam(required = false) Integer productId, @AuthenticationPrincipal Session session) throws SQLException {
        return forRole(service.batches(productId), session);
    }

    /** Các lô đã hết hạn hoặc hết hạn trong {@code days} ngày tới. */
    @GetMapping("/expiring")
    public List<Batch> expiring(@RequestParam(defaultValue = "30") int days, @AuthenticationPrincipal Session session) throws SQLException {
        return forRole(service.expiring(days), session);
    }

    @PutMapping("/batches/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public Batch updateBatch(@PathVariable int id, @RequestBody BatchRequest body) throws SQLException {
        return service.updateBatch(id, body);
    }

    @PostMapping("/receipts")
    @ResponseStatus(HttpStatus.CREATED)
    public Receipt createReceipt(@RequestBody ReceiptRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return service.createReceipt(body, session.employeeId());
    }

    /** 200 phiếu nhập gần nhất. */
    @GetMapping("/receipts")
    @PreAuthorize("hasRole('MANAGER')")
    public List<Receipt> receipts() throws SQLException {
        return service.receipts();
    }

    @GetMapping("/receipts/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public Receipt receipt(@PathVariable int id) throws SQLException {
        return service.receipt(id);
    }

    @PostMapping("/receipts/{id}/cancel")
    @PreAuthorize("hasRole('MANAGER')")
    public Receipt cancelReceipt(@PathVariable int id, @AuthenticationPrincipal Session session) throws SQLException {
        return service.cancelReceipt(id, session.employeeId());
    }

    private static List<Batch> forRole(List<Batch> batches, Session session) {
        return session.role() == Role.MANAGER ? batches : batches.stream().map(Batch::withoutCost).toList();
    }

    @GetMapping("/transactions")
    public List<InventoryTransaction> history(@RequestParam(required = false) Integer productId) throws SQLException {
        return service.history(productId);
    }
}
