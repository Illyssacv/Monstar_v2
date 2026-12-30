package com.monstaring.controller;

import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.RateLimits;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.ShippingPolicy;
import com.monstaring.model.ShopAccount;
import com.monstaring.model.ShopProduct;
import com.monstaring.model.Voucher;
import com.monstaring.service.ShopAccountService;
import com.monstaring.service.ShopService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;

/** Web bán hàng cho khách (storefront/): công khai, khách không cần tài khoản. */
@RestController
@RequestMapping("/api/shop")
public class ShopController {

    private final ShopService service;
    private final ShopAccountService accounts;
    private final RateLimits limits;

    public ShopController(ShopService service, ShopAccountService accounts, RateLimits limits) {
        this.service = service;
        this.accounts = accounts;
        this.limits = limits;
    }

    @GetMapping("/products")
    public List<ShopProduct> products() throws SQLException {
        return service.products();
    }

    @GetMapping("/shipping")
    public ShippingPolicy shipping() {
        return service.shipping();
    }

    @GetMapping("/voucher")
    public Voucher voucher(@RequestParam(required = false) String code) throws SQLException {
        return service.voucher(code);
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OnlineOrder placeOrder(@RequestBody ShopOrderRequest body, HttpServletRequest request) throws Exception {
        ShopAccount account = accounts.find(request.getHeader("Authorization"));
        return limits.countShopOrder(request, () -> service.placeOrder(body, account));
    }

    @GetMapping("/orders/{token}")
    public OnlineOrder track(@PathVariable String token) throws SQLException {
        return service.track(token);
    }

    @PostMapping("/orders/{token}/cancel")
    public OnlineOrder cancel(@PathVariable String token) throws SQLException {
        return service.cancel(token);
    }
}
