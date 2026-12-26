package com.monstaring.service;

import com.monstaring.dao.AuditDao;
import com.monstaring.security.Session;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;

/**
 * Ghi nhật ký thao tác trong cùng transaction với thao tác đó: thao tác bị rollback thì nhật ký cũng không còn,
 * và không có thao tác nào thành công mà thiếu nhật ký.
 */
@Component
public class Audit {

    private final AuditDao dao;

    public Audit(AuditDao dao) { this.dao = dao; }

    /** Người làm là người đang đăng nhập của request hiện tại; không có thì là hệ thống. */
    public void record(Connection c, String action, String target, String detail) throws SQLException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        Session s = auth != null && auth.getPrincipal() instanceof Session session ? session : null;
        dao.insert(c, s == null ? null : s.employeeId(), s == null ? "hệ thống" : s.username(),
                action, cut(target, 200), cut(detail, 500));
    }

    /** 420000 → "420.000 ₫" */
    static String vnd(BigDecimal amount) { return String.format(Locale.of("vi", "VN"), "%,.0f ₫", amount); }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
