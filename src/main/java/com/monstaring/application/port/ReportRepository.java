package com.monstaring.application.port;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Cổng truy cập dữ liệu; hiện thực: infrastructure.persistence.JdbcReportRepository. */
public interface ReportRepository {

    Map<String, Object> summary(LocalDate from, LocalDate to);
    List<Map<String, Object>> revenueByDay(LocalDate from, LocalDate to);
    List<Map<String, Object>> topProducts(LocalDate from, LocalDate to, int limit);
}
