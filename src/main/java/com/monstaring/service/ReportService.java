package com.monstaring.service;

import com.monstaring.dao.ReportDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** UC-01 Sales Report & Analytics (Manager). */
public class ReportService {

    private final ReportDao dao;

    public ReportService(ReportDao dao) { this.dao = dao; }

    public Map<String, Object> sales(LocalDate from, LocalDate to) throws SQLException {
        if (to.isBefore(from)) throw ApiException.badRequest("Ngày kết thúc phải sau ngày bắt đầu");
        return Database.run(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("from", from);
            m.put("to", to);
            m.put("summary", dao.summary(c, from, to));
            m.put("byDay", dao.revenueByDay(c, from, to));
            m.put("topProducts", dao.topProducts(c, from, to, 5));
            return m;
        });
    }
}
