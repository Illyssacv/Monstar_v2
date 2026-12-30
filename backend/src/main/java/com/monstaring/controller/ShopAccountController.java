package com.monstaring.controller;

import com.monstaring.dto.ShopAccountRequest;
import com.monstaring.dto.ShopLoginRequest;
import com.monstaring.http.RateLimits;
import com.monstaring.model.ShopAccount;
import com.monstaring.model.ShopOrderSummary;
import com.monstaring.service.ShopAccountService;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/** Tài khoản khách trên web. Phiên của khách tách hẳn phiên nhân viên: token này không mở được API nào ngoài /api/shop. */
@RestController
@RequestMapping("/api/shop/account")
public class ShopAccountController {

    private static final String AUTH = "Authorization";

    private final ShopAccountService service;
    private final RateLimits limits;

    public ShopAccountController(ShopAccountService service, RateLimits limits) {
        this.service = service;
        this.limits = limits;
    }

    public record EmailRequest(String email) {}

    @GetMapping("/available")
    public Map<String, Object> available() {
        return Map.of("available", service.available());
    }

    @PostMapping("/code")
    public Map<String, Object> sendCode(@RequestBody EmailRequest body, HttpServletRequest request) {
        limits.shopCode(request);
        return service.sendCode(body.email());
    }

    @PostMapping("/login")
    public ShopAccountService.Login login(@RequestBody ShopLoginRequest body) throws SQLException {
        return service.login(body);
    }

    @GetMapping
    public ShopAccount get(@RequestHeader(name = AUTH, required = false) String auth) throws SQLException {
        return service.require(auth);
    }

    @PutMapping
    public ShopAccount update(@RequestHeader(name = AUTH, required = false) String auth, @RequestBody ShopAccountRequest body) throws SQLException {
        return service.update(auth, body);
    }

    @GetMapping("/orders")
    public List<ShopOrderSummary> orders(@RequestHeader(name = AUTH, required = false) String auth) throws SQLException {
        return service.orders(auth);
    }

    /** Mã các sản phẩm khách từng mua, để gợi ý mua lại. */
    @GetMapping("/products")
    public List<Integer> boughtProducts(@RequestHeader(name = AUTH, required = false) String auth) throws SQLException {
        return service.boughtProducts(auth);
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(@RequestHeader(name = AUTH, required = false) String auth) throws SQLException {
        service.logout(auth);
        return Map.of("ok", true);
    }

    @DeleteMapping
    public Map<String, Object> delete(@RequestHeader(name = AUTH, required = false) String auth) throws SQLException {
        service.delete(auth);
        return Map.of("ok", true);
    }
}
