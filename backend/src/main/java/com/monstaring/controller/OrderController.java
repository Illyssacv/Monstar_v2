package com.monstaring.controller;

import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.QrRequest;
import com.monstaring.dto.ReturnRequest;
import com.monstaring.dto.StatusRequest;
import com.monstaring.model.Order;
import com.monstaring.model.PaymentQr;
import com.monstaring.security.Session;
import com.monstaring.service.OrderService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/** UC-05 POS + UC-07 Invoice Management – CASHIER trở lên. */
@RestController
@RequestMapping("/api/orders")
@PreAuthorize("hasRole('CASHIER')")
public class OrderController {

    private final OrderService service;

    public OrderController(OrderService service) { this.service = service; }

    @PostMapping("/checkout")
    @ResponseStatus(HttpStatus.CREATED)
    public Order checkout(@RequestBody CheckoutRequest body, @AuthenticationPrincipal Session session)
            throws SQLException {
        return service.checkout(body, session.employeeId());
    }

    /** GET /api/orders?from=2026-12-01&to=2026-12-07&status=PAID&q=HD, mặc định 30 ngày gần nhất. status=OPEN: đơn online chưa xong */
    @GetMapping
    public List<Order> search(@RequestParam(required = false) LocalDate from,
                              @RequestParam(required = false) LocalDate to,
                              @RequestParam(required = false) String status,
                              @RequestParam(required = false) String q) throws SQLException {
        if (to == null) to = LocalDate.now();
        if (from == null) from = to.minusDays(30);
        return service.search(from, to, status, q);
    }

    @GetMapping("/{id}")
    public Order get(@PathVariable int id) throws SQLException {
        return service.get(id);
    }

    @PutMapping("/{id}/status")
    public Order changeStatus(@PathVariable int id, @RequestBody StatusRequest body,
                              @AuthenticationPrincipal Session session) throws SQLException {
        return service.changeStatus(id, body.status(), body.reason(), session.employeeId());
    }

    /** Trả một phần hoặc toàn bộ hàng của hóa đơn đã thanh toán. */
    @PostMapping("/{id}/returns")
    @ResponseStatus(HttpStatus.CREATED)
    public Order returnItems(@PathVariable int id, @RequestBody ReturnRequest body,
                             @AuthenticationPrincipal Session session) throws SQLException {
        return service.returnItems(id, body, session.employeeId());
    }

    /** Mã VietQR cho lần bán sắp thanh toán. Thanh toán xong gửi {@code code} nhận được vào /checkout. */
    @PostMapping("/qr")
    public PaymentQr newPaymentQr(@RequestBody QrRequest body) {
        return service.newPaymentQr(body.amount());
    }

    /** Mã VietQR của đơn online chưa thu tiền. */
    @GetMapping("/{id}/qr")
    public PaymentQr paymentQr(@PathVariable int id) throws SQLException {
        return service.paymentQr(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('MANAGER')")
    public void delete(@PathVariable int id) throws SQLException {
        service.delete(id);
    }
}
