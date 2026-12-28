package com.monstaring.dto;

import java.math.BigDecimal;
import java.util.List;

/** Body của POST /api/shop/orders (khách đặt hàng trên web). */
public record ShopOrderRequest(
        String recipientName,
        String phone,
        String address,
        String note,
        String paymentMethod,        // CASH | QR, thu khi giao hàng
        BigDecimal expectedTotal,    // tổng tiền khách đang thấy; giá vừa đổi thì từ chối để khách xem lại
        List<CheckoutRequest.Line> items,
        String trackingToken,        // 32 ký tự ngẫu nhiên do web sinh; gửi lại cùng mã thì nhận lại đơn cũ. null: server tự sinh
        String voucherCode           // mã khuyến mãi, null = không dùng
) {}
