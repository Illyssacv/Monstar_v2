package com.monstaring.model;

import java.time.OffsetDateTime;
import java.util.List;

/** Đơn online đã xác nhận, cho người đóng gói. Cố ý không có tên, số điện thoại, địa chỉ, ghi chú của khách và số tiền. */
public record PackingOrder(
        Integer orderId,
        String code,
        OffsetDateTime confirmedAt,
        OffsetDateTime packedAt,
        String packedByName,
        List<Item> items
) {
    public record Item(Integer productId, String name, String barcode, String unit, String imageUrl, int quantity) {}
}
