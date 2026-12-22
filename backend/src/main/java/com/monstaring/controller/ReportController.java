package com.monstaring.controller;

import com.monstaring.service.ReportService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Map;

/** UC-01 Sales Report & Analytics – MANAGER. */
@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasRole('MANAGER')")
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) { this.service = service; }

    /** GET /api/reports/sales?from=2026-12-01&to=2026-12-31, mặc định từ đầu tháng tới nay */
    @GetMapping("/sales")
    public Map<String, Object> sales(@RequestParam(required = false) LocalDate from,
                                     @RequestParam(required = false) LocalDate to) throws SQLException {
        if (to == null) to = LocalDate.now();
        if (from == null) from = to.withDayOfMonth(1);
        return service.sales(from, to);
    }
}
