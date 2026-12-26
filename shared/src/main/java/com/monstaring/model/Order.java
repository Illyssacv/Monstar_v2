package com.monstaring.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Bảng orders (hóa đơn) + danh sách chi tiết. {@code online}: đơn khách đặt trên web.
 * finalAmount = totalAmount − discount + shippingFee, không đổi khi khách trả hàng; refundedAmount là tổng đã hoàn.
 * Danh sách hóa đơn không kèm {@code items} và {@code returns}.
 */
public record Order(
        Integer id,
        String code,
        Integer customerId,
        String customerName,
        Integer employeeId,
        String employeeName,
        BigDecimal totalAmount,
        BigDecimal discount,
        BigDecimal shippingFee,
        BigDecimal finalAmount,
        BigDecimal refundedAmount,
        String paymentMethod,
        String status,
        String note,
        OffsetDateTime createdAt,
        boolean online,
        List<OrderItem> items,
        List<OrderReturn> returns
) {
    /** Phần giảm giá trừ vào mỗi lần trả hàng làm tròn tới 1.000 ₫, để số tiền hoàn trả được bằng tiền mặt. */
    private static final BigDecimal STEP = BigDecimal.valueOf(1000);

    /**
     * Tiền hoàn nếu khách trả thêm {@code quantities} (mã sản phẩm → số lượng). Giảm giá chia theo giá trị hàng và tính
     * trên tổng số đã trả, nên trả lẻ nhiều lần thì tổng hoàn vẫn đúng bằng số đã thu. Phí giao hàng không hoàn.
     */
    public BigDecimal refundFor(Map<Integer, Integer> quantities) {
        BigDecimal goods = BigDecimal.ZERO;
        for (OrderItem i : items) {
            goods = goods.add(i.unitPrice().multiply(BigDecimal.valueOf(i.returnedQuantity() + quantities.getOrDefault(i.productId(), 0))));
        }
        BigDecimal paid = totalAmount.subtract(discount);
        if (goods.compareTo(totalAmount) == 0) return paid.subtract(refundedAmount);
        BigDecimal share = discount.multiply(goods).divide(totalAmount.multiply(STEP), 0, RoundingMode.HALF_UP).multiply(STEP);
        return goods.subtract(share).min(paid).max(refundedAmount).subtract(refundedAmount);
    }

    public Order withDetails(List<OrderItem> newItems, List<OrderReturn> newReturns) {
        return new Order(id, code, customerId, customerName, employeeId, employeeName,
                totalAmount, discount, shippingFee, finalAmount, refundedAmount, paymentMethod, status, note, createdAt, online,
                newItems, newReturns);
    }
}
