package com.monstaring.handler;

import com.monstaring.http.Router;
import com.monstaring.model.Role;
import com.monstaring.service.ReportService;

import java.time.LocalDate;

/** UC-01 Sales Report & Analytics – MANAGER. */
public class ReportHandler {

    private final ReportService service;

    public ReportHandler(ReportService service) { this.service = service; }

    /**
     * Đăng ký endpoint báo cáo doanh thu (UC-01, chỉ MANAGER):
     * {@code GET /api/reports/sales?from=YYYY-MM-DD&to=YYYY-MM-DD}.
     *
     * @param r router HTTP trung tâm
     */
    public void register(Router r) {
        // GET /api/reports/sales?from=2026-12-01&to=2026-12-31
        r.get("/api/reports/sales", Role.MANAGER, ctx -> {
            LocalDate to = ctx.queryDate("to", LocalDate.now());
            LocalDate from = ctx.queryDate("from", to.withDayOfMonth(1));
            ctx.ok(service.sales(from, to));
        });
    }
}
