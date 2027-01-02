package com.monstaring.controller;

import com.monstaring.dto.AppointmentRequest;
import com.monstaring.dto.AppointmentStatusRequest;
import com.monstaring.model.Appointment;
import com.monstaring.model.HotelBoard;
import com.monstaring.model.ServiceDay;
import com.monstaring.security.Session;
import com.monstaring.service.AppointmentService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/** Lịch dịch vụ và khách sạn thú cưng. Người làm chỉ thấy việc của mình, không có thông tin liên hệ của khách. */
@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {

    private final AppointmentService service;

    public AppointmentController(AppointmentService service) { this.service = service; }

    @GetMapping("/day")
    @PreAuthorize("hasRole('CASHIER')")
    public ServiceDay day(@RequestParam LocalDate date) throws SQLException { return service.day(date); }

    @GetMapping("/hotel")
    @PreAuthorize("hasRole('CASHIER')")
    public HotelBoard hotel(@RequestParam LocalDate from, @RequestParam LocalDate to) throws SQLException { return service.hotel(from, to); }

    @GetMapping("/pending")
    @PreAuthorize("hasRole('CASHIER')")
    public List<Appointment> pending() throws SQLException { return service.pending(); }

    /** Đã làm xong, chưa tính tiền. */
    @GetMapping("/unpaid")
    @PreAuthorize("hasRole('CASHIER')")
    public List<Appointment> unpaid() throws SQLException { return service.unpaid(); }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('ASSISTANT')")
    public List<Appointment> mine(@RequestParam LocalDate date, @AuthenticationPrincipal Session session) throws SQLException { return service.mine(session, date); }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('CASHIER')")
    public Appointment get(@PathVariable long id) throws SQLException { return service.get(id); }

    @PostMapping
    @PreAuthorize("hasRole('CASHIER')")
    public Appointment create(@RequestBody AppointmentRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return service.create(body, session.employeeId());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('CASHIER')")
    public Appointment update(@PathVariable long id, @RequestBody AppointmentRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return service.update(id, body, session.employeeId());
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('CASHIER')")
    public Appointment changeStatus(@PathVariable long id, @RequestBody AppointmentStatusRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return service.changeStatus(id, body.status(), body.note(), session.employeeId());
    }

    @PutMapping("/{id}/work")
    @PreAuthorize("hasRole('ASSISTANT')")
    public Appointment work(@PathVariable long id, @RequestBody AppointmentStatusRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return service.work(id, body.status(), body.note(), session);
    }
}
