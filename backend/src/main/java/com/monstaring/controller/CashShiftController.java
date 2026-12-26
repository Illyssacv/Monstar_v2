package com.monstaring.controller;

import com.monstaring.dto.CloseShiftRequest;
import com.monstaring.dto.OpenShiftRequest;
import com.monstaring.model.CashShift;
import com.monstaring.security.Session;
import com.monstaring.service.CashShiftService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/** Ca thu ngân: mở ca, chốt ca, đối chiếu tiền mặt. */
@RestController
@RequestMapping("/api/cash-shifts")
@PreAuthorize("hasRole('CASHIER')")
public class CashShiftController {

    private final CashShiftService service;

    public CashShiftController(CashShiftService service) { this.service = service; }

    /** Ca đang mở của người gọi, 204 nếu chưa mở. */
    @GetMapping("/current")
    public ResponseEntity<CashShift> current(@AuthenticationPrincipal Session session) throws SQLException {
        return service.current(session.employeeId()).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    @GetMapping
    public List<CashShift> list(@RequestParam(required = false) LocalDate from,
                                @RequestParam(required = false) LocalDate to,
                                @AuthenticationPrincipal Session session) throws SQLException {
        if (to == null) to = LocalDate.now();
        if (from == null) from = to.minusDays(30);
        return service.list(from, to, session);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CashShift open(@RequestBody OpenShiftRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return service.open(body, session.employeeId());
    }

    @PostMapping("/{id}/close")
    public CashShift close(@PathVariable int id, @RequestBody CloseShiftRequest body,
                           @AuthenticationPrincipal Session session) throws SQLException {
        return service.close(id, body, session);
    }
}
