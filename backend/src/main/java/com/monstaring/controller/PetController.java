package com.monstaring.controller;

import com.monstaring.dto.FoodRequest;
import com.monstaring.dto.PetRequest;
import com.monstaring.dto.VaccinationRequest;
import com.monstaring.model.Pet;
import com.monstaring.model.PetDetail;
import com.monstaring.security.Session;
import com.monstaring.service.PetProfiles;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/** Hồ sơ thú cưng ở quầy. Có thông tin chủ nên cần quyền thu ngân, giống hồ sơ khách hàng. */
@RestController
@RequestMapping("/api/pets")
@PreAuthorize("hasRole('CASHIER')")
public class PetController {

    private final PetProfiles pets;

    public PetController(PetProfiles pets) { this.pets = pets; }

    @GetMapping
    public List<Pet> search(@RequestParam(required = false) String q, @RequestParam(required = false) Integer customerId,
                            @RequestParam(defaultValue = "false") boolean due) throws SQLException {
        return pets.search(q == null || q.isBlank() ? null : q.trim(), customerId, due);
    }

    @GetMapping("/{id}")
    public PetDetail get(@PathVariable long id) throws SQLException { return pets.get(id); }

    @PostMapping
    public PetDetail create(@RequestBody PetRequest body) throws SQLException { return pets.create(body); }

    @PutMapping("/{id}")
    public PetDetail update(@PathVariable long id, @RequestBody PetRequest body) throws SQLException { return pets.update(id, body); }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable long id) throws SQLException {
        pets.delete(id);
        return Map.of("ok", true);
    }

    @PutMapping("/{id}/food")
    public PetDetail setFood(@PathVariable long id, @RequestBody FoodRequest body) throws SQLException { return pets.setFood(id, body); }

    @PostMapping("/{id}/vaccinations")
    public PetDetail addVaccination(@PathVariable long id, @RequestBody VaccinationRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return pets.addVaccination(id, body, session.employeeId());
    }

    @DeleteMapping("/{id}/vaccinations/{vaccinationId}")
    public PetDetail deleteVaccination(@PathVariable long id, @PathVariable long vaccinationId) throws SQLException {
        return pets.deleteVaccination(id, vaccinationId);
    }
}
