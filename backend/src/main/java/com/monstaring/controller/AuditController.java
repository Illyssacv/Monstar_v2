package com.monstaring.controller;

import com.monstaring.dao.AuditDao;
import com.monstaring.db.Database;
import com.monstaring.model.AuditEntry;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/** Nhật ký thao tác – chỉ MANAGER xem, không ai sửa hay xóa được qua API. */
@RestController
@RequestMapping("/api/audit")
@PreAuthorize("hasRole('MANAGER')")
public class AuditController {

    private final Database db;
    private final AuditDao dao;

    public AuditController(Database db, AuditDao dao) {
        this.db = db;
        this.dao = dao;
    }

    /** GET /api/audit?from=2026-12-01&to=2026-12-07&q=giá, mặc định 7 ngày gần nhất */
    @GetMapping
    public List<AuditEntry> search(@RequestParam(required = false) LocalDate from,
                                   @RequestParam(required = false) LocalDate to,
                                   @RequestParam(required = false) String q) throws SQLException {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(6) : from;
        return db.run(c -> dao.search(c, start, end, q));
    }
}
