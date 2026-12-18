package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;
import com.monstaring.application.port.*;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** UC-01 Sales Report & Analytics (Manager). */
public class ReportService {

    private final TransactionManager tx;
    private final ReportRepository repo;

    public ReportService(ReportRepository repo, TransactionManager tx) {
        this.tx = tx;
        this.repo = repo;
    }

    public Map<String, Object> sales(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) throw BusinessException.badRequest("Ngày kết thúc phải sau ngày bắt đầu");
        return tx.inTransaction(() -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("from", from);
            m.put("to", to);
            m.put("summary", repo.summary(from, to));
            m.put("byDay", repo.revenueByDay(from, to));
            m.put("topProducts", repo.topProducts(from, to, 5));
            return m;
        });
    }
}
