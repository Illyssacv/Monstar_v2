package com.monstaring.controller;

import com.monstaring.dto.InventoryRequest;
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

    @GetMapping("/transactions")
    public List<InventoryTransaction> history(@RequestParam(required = false) Integer productId) throws SQLException {
        return service.history(productId);
    }
}
