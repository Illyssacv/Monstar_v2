package com.monstaring.service;

import com.monstaring.log.Log;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.SQLException;

/** Chạy nền mỗi phút: hủy đơn online chờ quá hạn để hàng đang giữ quay lại kho. */
@Component
public class PendingOrderCleaner {

    private static final Log log = Log.of(PendingOrderCleaner.class);

    private final ShopService shop;

    public PendingOrderCleaner(ShopService shop) { this.shop = shop; }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    void run() {
        try {
            int cancelled = shop.cancelExpired();
            if (cancelled > 0) log.info("Đã tự hủy {} đơn online chờ quá hạn và hoàn kho", cancelled);
        } catch (SQLException e) {
            log.warn("Chưa hủy được đơn quá hạn, sẽ thử lại sau", e);
        }
    }
}
