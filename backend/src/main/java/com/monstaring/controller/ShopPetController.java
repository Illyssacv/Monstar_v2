package com.monstaring.controller;

import com.monstaring.dto.AppointmentRequest;
import com.monstaring.dto.PetRequest;
import com.monstaring.model.Appointment;
import com.monstaring.model.PetDetail;
import com.monstaring.model.ShopServices;
import com.monstaring.service.AppointmentService;
import com.monstaring.service.PetProfiles;
import com.monstaring.service.ShopAccountService;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Dịch vụ, hồ sơ thú cưng và lịch hẹn trên web khách. Xem dịch vụ và giờ trống thì công khai, còn lại cần khách đăng nhập. */
@RestController
@RequestMapping("/api/shop")
public class ShopPetController {

    private static final String AUTH = "Authorization";

    private final AppointmentService appointments;
    private final PetProfiles pets;
    private final ShopAccountService accounts;

    public ShopPetController(AppointmentService appointments, PetProfiles pets, ShopAccountService accounts) {
        this.appointments = appointments;
        this.pets = pets;
        this.accounts = accounts;
    }

    @GetMapping("/services")
    public ShopServices services() throws SQLException { return appointments.shopServices(); }

    @GetMapping("/services/{id}/slots")
    public List<ShopServices.Slot> slots(@PathVariable int id, @RequestParam LocalDate date) throws SQLException { return appointments.slots(id, date); }

    @GetMapping("/services/rooms")
    public Map<String, Object> rooms(@RequestParam LocalDate from, @RequestParam LocalDate to) throws SQLException {
        return Map.of("free", appointments.roomFree(from, to));
    }

    @GetMapping("/account/pets")
    public List<PetDetail> pets(@RequestHeader(name = AUTH, required = false) String auth) throws SQLException { return pets.ofAccount(accounts.require(auth)); }

    @PostMapping("/account/pets")
    public PetDetail createPet(@RequestHeader(name = AUTH, required = false) String auth, @RequestBody PetRequest body) throws SQLException {
        return pets.createFor(accounts.require(auth), body);
    }

    @PutMapping("/account/pets/{id}")
    public PetDetail updatePet(@RequestHeader(name = AUTH, required = false) String auth, @PathVariable long id, @RequestBody PetRequest body) throws SQLException {
        return pets.updateFor(accounts.require(auth), id, body);
    }

    @DeleteMapping("/account/pets/{id}")
    public Map<String, Object> deletePet(@RequestHeader(name = AUTH, required = false) String auth, @PathVariable long id) throws SQLException {
        pets.deleteFor(accounts.require(auth), id);
        return Map.of("ok", true);
    }

    @GetMapping("/account/appointments")
    public List<Appointment> appointments(@RequestHeader(name = AUTH, required = false) String auth) throws SQLException {
        return appointments.ofAccount(accounts.require(auth));
    }

    @PostMapping("/account/appointments")
    public Appointment book(@RequestHeader(name = AUTH, required = false) String auth, @RequestBody AppointmentRequest body) throws SQLException {
        return appointments.book(accounts.require(auth), body);
    }

    @PostMapping("/account/appointments/{id}/cancel")
    public Appointment cancel(@RequestHeader(name = AUTH, required = false) String auth, @PathVariable long id) throws SQLException {
        return appointments.cancelBy(accounts.require(auth), id);
    }
}
