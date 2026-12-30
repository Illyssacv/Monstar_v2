package com.monstaring.controller;

import com.monstaring.model.HotelRoom;
import com.monstaring.model.PetService;
import com.monstaring.service.PetServiceCatalog;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/** Danh mục dịch vụ và phòng khách sạn thú cưng. */
@RestController
@RequestMapping("/api/services")
public class PetServiceController {

    private final PetServiceCatalog catalog;

    public PetServiceController(PetServiceCatalog catalog) { this.catalog = catalog; }

    public record RoomRequest(String name) {}

    @GetMapping
    @PreAuthorize("hasRole('CASHIER')")
    public List<PetService> list() throws SQLException { return catalog.list(); }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER')")
    public PetService create(@RequestBody PetService body) throws SQLException { return catalog.create(body); }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public PetService update(@PathVariable int id, @RequestBody PetService body) throws SQLException { return catalog.update(id, body); }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public Map<String, Object> delete(@PathVariable int id) throws SQLException {
        catalog.delete(id);
        return Map.of("ok", true);
    }

    @GetMapping("/rooms")
    @PreAuthorize("hasRole('CASHIER')")
    public List<HotelRoom> rooms() throws SQLException { return catalog.rooms(); }

    @PostMapping("/rooms")
    @PreAuthorize("hasRole('MANAGER')")
    public List<HotelRoom> addRoom(@RequestBody RoomRequest body) throws SQLException { return catalog.addRoom(body.name()); }

    @DeleteMapping("/rooms/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public List<HotelRoom> deleteRoom(@PathVariable int id) throws SQLException { return catalog.deleteRoom(id); }
}
