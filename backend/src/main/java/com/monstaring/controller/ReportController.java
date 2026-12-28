package com.monstaring.controller;

import com.monstaring.model.ProfitReport;
import com.monstaring.service.ReportService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

    /** Lãi gộp theo ngày và theo sản phẩm, cùng khoảng ngày mặc định. */
    @GetMapping("/profit")
    public ProfitReport profit(@RequestParam(required = false) LocalDate from,
                               @RequestParam(required = false) LocalDate to) throws SQLException {
        if (to == null) to = LocalDate.now();
        if (from == null) from = to.withDayOfMonth(1);
        return service.profit(from, to);
    }

    /** Cả hai báo cáo trong một file Excel. */
    @GetMapping("/sales.xlsx")
    public ResponseEntity<byte[]> excel(@RequestParam LocalDate from, @RequestParam LocalDate to) throws SQLException {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header("Content-Disposition", "attachment; filename=\"bao-cao_" + from + "_" + to + ".xlsx\"")
                .body(service.excel(from, to));
    }
}
