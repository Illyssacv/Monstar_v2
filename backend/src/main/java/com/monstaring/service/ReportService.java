package com.monstaring.service;

import com.monstaring.dao.ReportDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.model.ProfitReport;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** UC-01 Sales Report & Analytics (Manager). */
@Service
public class ReportService {

    private final Database db;
    private final ReportDao dao;

    public ReportService(Database db, ReportDao dao) {
        this.db = db;
        this.dao = dao;
    }

    public ProfitReport profit(LocalDate from, LocalDate to) throws SQLException {
        if (to.isBefore(from)) throw ApiException.badRequest("Ngày kết thúc phải sau ngày bắt đầu");
        return db.run(c -> new ProfitReport(from, to, dao.profit(c, from, to), dao.profitByDay(c, from, to), dao.profitByProduct(c, from, to)));
    }

    /** Doanh thu và lãi gộp thành file .xlsx. */
    public byte[] excel(LocalDate from, LocalDate to) throws SQLException {
        return ReportExcel.write(sales(from, to), profit(from, to));
    }

    public Map<String, Object> sales(LocalDate from, LocalDate to) throws SQLException {
        if (to.isBefore(from)) throw ApiException.badRequest("Ngày kết thúc phải sau ngày bắt đầu");
        return db.run(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("from", from);
            m.put("to", to);
            m.put("summary", dao.summary(c, from, to));
            m.put("byDay", dao.revenueByDay(c, from, to));
            m.put("topProducts", dao.topProducts(c, from, to, 5));
            m.put("services", dao.services(c, from, to));
            return m;
        });
    }
}
