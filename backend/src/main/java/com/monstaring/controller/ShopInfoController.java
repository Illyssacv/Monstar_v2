package com.monstaring.controller;

import com.monstaring.model.ShopInfo;
import com.monstaring.payment.VietQr;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thông tin cửa hàng để in hóa đơn, lấy từ cấu hình. */
@RestController
public class ShopInfoController {

    private final ShopInfo info;

    public ShopInfoController(@Value("${shop.name}") String name, @Value("${shop.address}") String address,
                              @Value("${shop.phone}") String phone, @Value("${receipt.width-mm}") int width, VietQr qr) {
        if (width < 40 || width > 210) throw new IllegalStateException("receipt.width-mm phải từ 40 đến 210");
        info = new ShopInfo(name, address, phone, width, qr.enabled());
    }

    @GetMapping("/api/shop-info")
    @PreAuthorize("hasRole('CASHIER')")
    public ShopInfo get() { return info; }
}
