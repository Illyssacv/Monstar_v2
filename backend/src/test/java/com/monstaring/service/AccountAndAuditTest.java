package com.monstaring.service;

import com.monstaring.dao.AuditDao;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.EmployeeRequest;
import com.monstaring.dto.LoginRequest;
import com.monstaring.dto.LoginResponse;
import com.monstaring.dto.PasswordRequest;
import com.monstaring.dto.ProductRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.AuditEntry;
import com.monstaring.model.Product;
import com.monstaring.model.Role;
import com.monstaring.security.Session;
import com.monstaring.security.SessionStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Mật khẩu tạm và nhật ký thao tác. */
class AccountAndAuditTest extends DatabaseTest {

    @Autowired AuthService auth;
    @Autowired EmployeeService employees;
    @Autowired ProductService products;
    @Autowired OrderService orders;
    @Autowired SessionStore sessions;
    @Autowired AuditDao audit;
    private Session manager;

    @BeforeEach
    void loginManager() throws Exception {
        execute("DELETE FROM audit_log");
        manager = session(auth.login(new LoginRequest("manager01", "123456"), "127.0.0.1"));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(manager, null, List.of()));
    }

    @AfterEach
    void logout() { SecurityContextHolder.clearContext(); }

    @Test
    void newEmployeeMustChangeTemporaryPassword() throws Exception {
        employees.create(employee("nv-moi", "tam-thoi-1"));
        LoginResponse first = auth.login(new LoginRequest("nv-moi", "tam-thoi-1"), "127.0.0.1");
        assertTrue(first.mustChangePassword());

        Session s = session(first);
        assertThrows(ApiException.class, () -> auth.changePassword(new PasswordRequest("sai", "mat-khau-moi"), s));
        assertThrows(ApiException.class, () -> auth.changePassword(new PasswordRequest("tam-thoi-1", "tam-thoi-1"), s), "phải khác mật khẩu cũ");
        assertThrows(ApiException.class, () -> auth.changePassword(new PasswordRequest("tam-thoi-1", "12345678"), s), "quá dễ đoán");
        String otherDevice = auth.login(new LoginRequest("nv-moi", "tam-thoi-1"), "127.0.0.1").token();
        auth.changePassword(new PasswordRequest("tam-thoi-1", "mat-khau-moi"), s);

        assertFalse(session(first).mustChangePassword(), "phiên đang dùng được mở đủ quyền ngay");
        assertTrue(sessions.find(otherDevice).isEmpty(), "máy khác bị đăng xuất");
        assertFalse(auth.login(new LoginRequest("nv-moi", "mat-khau-moi"), "127.0.0.1").mustChangePassword());
    }

    @Test
    void passwordResetByManagerIsTemporary() throws Exception {
        int id = employees.create(employee("nv-quen", "tam-thoi-1")).id();
        auth.changePassword(new PasswordRequest("tam-thoi-1", "mat-khau-moi"), session(auth.login(new LoginRequest("nv-quen", "tam-thoi-1"), "127.0.0.1")));
        employees.update(id, employee("nv-quen", null), manager);
        assertFalse(auth.login(new LoginRequest("nv-quen", "mat-khau-moi"), "127.0.0.1").mustChangePassword(), "sửa thông tin khác thì giữ nguyên");
        employees.update(id, employee("nv-quen", "dat-lai-222"), manager);
        assertTrue(auth.login(new LoginRequest("nv-quen", "dat-lai-222"), "127.0.0.1").mustChangePassword());
    }

    @Test
    void recordsPriceChangeWithWhoAndHowMuch() throws Exception {
        Product p = products.get(PRODUCT);
        products.update(PRODUCT, request(p, new BigDecimal(450_000)));
        AuditEntry e = last();
        assertEquals(List.of("manager01", "Sửa sản phẩm", p.name(), "giá 420.000 đ → 450.000 đ"),
                List.of(e.username(), e.action(), e.target(), e.detail()));

        assertThrows(ApiException.class, () -> products.update(PRODUCT, request(p, BigDecimal.ONE)), "version cũ");
        assertEquals(1, count("audit_log"), "sửa thất bại thì không ghi");
        Product now = products.get(PRODUCT);
        products.update(PRODUCT, request(now, now.price()));
        assertEquals(1, count("audit_log"), "lưu mà không đổi gì thì không ghi");
        products.update(PRODUCT, request(products.get(PRODUCT), p.price()));
    }

    @Test
    void recordsCancelledInvoiceOnce() throws Exception {
        var o = orders.checkout(new CheckoutRequest(null, List.of(new CheckoutRequest.Line(PRODUCT, 1)), null, "CASH", null, null, null, null, null, null), EMPLOYEE);
        orders.changeStatus(o.id(), "CANCELLED", "khách trả", EMPLOYEE);
        orders.changeStatus(o.id(), "CANCELLED", "bấm lần nữa", EMPLOYEE);
        assertEquals(1, count("audit_log"));
        assertEquals("420.000 đ, trước đó: đã thanh toán – khách trả", last().detail());
    }

    // ---------- Helper ----------

    private AuditEntry last() throws Exception {
        return db.run(c -> audit.search(c, LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), null)).getFirst();
    }

    private Session session(LoginResponse r) { return sessions.find(r.token()).orElseThrow(); }

    private static EmployeeRequest employee(String username, String password) {
        return new EmployeeRequest("Nhân viên", username, password, Role.CASHIER, null, null, null, "ACTIVE");
    }

    private static ProductRequest request(Product p, BigDecimal price) {
        return new ProductRequest(p.categoryId(), p.name(), p.barcode(), price, null, null, null, null, p.unit(), p.description(), null, p.version());
    }
}
