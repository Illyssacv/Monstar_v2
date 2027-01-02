package com.monstaring.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Bảng orders (hóa đơn) + danh sách chi tiết. {@code online}: đơn khách đặt trên web.
 * discount là tổng các khoản giảm, trong đó voucherDiscount do mã {@code voucherCode} và pointsDiscount do đổi {@code pointsUsed} điểm.
 * pointRate: hệ số tích điểm theo hạng của khách lúc bán; pointsEarned: điểm hóa đơn này đang cộng cho khách.
 * finalAmount = totalAmount − discount + shippingFee, không đổi khi khách trả hàng; refundedAmount là tổng đã hoàn.
 * totalAmount gồm cả hàng và dịch vụ. Danh sách hóa đơn không kèm {@code items}, {@code returns} và {@code services}.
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
        String voucherCode,
        BigDecimal voucherDiscount,
        int pointsUsed,
        BigDecimal pointsDiscount,
        BigDecimal pointRate,
        int pointsEarned,
        BigDecimal shippingFee,
        BigDecimal finalAmount,
        BigDecimal refundedAmount,
        String paymentMethod,
        String status,
        String note,
        OffsetDateTime createdAt,
        boolean online,
        List<OrderItem> items,
        List<OrderReturn> returns,
        List<ServiceLine> services
) {
    /** Phần giảm giá trừ vào mỗi lần trả hàng làm tròn tới 1.000 đ, để số tiền hoàn trả được bằng tiền mặt. */
    private static final BigDecimal STEP = BigDecimal.valueOf(1000);

    /**
     * Tiền hoàn nếu khách trả thêm {@code quantities} (mã sản phẩm → số lượng). Giảm giá chia theo giá trị hàng và tính
     * trên tổng số đã trả, nên trả lẻ nhiều lần thì tổng hoàn vẫn đúng bằng số đã thu. Phí giao hàng không hoàn.
     */
    public BigDecimal refundFor(Map<Integer, Integer> quantities) {
        BigDecimal goods = returnedGoods(quantities);
        BigDecimal paid = totalAmount.subtract(discount);
        if (goods.compareTo(totalAmount) == 0) return paid.subtract(refundedAmount);
        BigDecimal share = discount.multiply(goods).divide(totalAmount.multiply(STEP), 0, RoundingMode.HALF_UP).multiply(STEP);
        return goods.subtract(share).min(paid).max(refundedAmount).subtract(refundedAmount);
    }

    /** Số điểm đã đổi được trả lại khi khách trả thêm {@code quantities}, chia theo giá trị hàng. Trả hết hàng thì trả đủ điểm. */
    public int pointsBackFor(Map<Integer, Integer> quantities) {
        return pointsBack(returnedGoods(quantities)) - pointsBack(returnedGoods(Map.of()));
    }

    /** Số điểm đã đổi mà khách chưa được trả lại qua các lần trả hàng. */
    public int pointsStillUsed() {
        return pointsUsed - pointsBack(returnedGoods(Map.of()));
    }

    /** Khoản thu ngân tự nhập. */
    public BigDecimal manualDiscount() {
        return discount.subtract(voucherDiscount).subtract(pointsDiscount);
    }

    private int pointsBack(BigDecimal goods) {
        return totalAmount.signum() == 0 ? 0 : BigDecimal.valueOf(pointsUsed).multiply(goods).divideToIntegralValue(totalAmount).intValue();
    }

    /** Giá trị hàng đã trả nếu tính cả {@code quantities}. */
    private BigDecimal returnedGoods(Map<Integer, Integer> quantities) {
        return items.stream()
                .map(i -> i.unitPrice().multiply(BigDecimal.valueOf(i.returnedQuantity() + quantities.getOrDefault(i.productId(), 0))))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Order withDetails(List<OrderItem> newItems, List<OrderReturn> newReturns, List<ServiceLine> newServices) {
        return new Order(id, code, customerId, customerName, employeeId, employeeName,
                totalAmount, discount, voucherCode, voucherDiscount, pointsUsed, pointsDiscount, pointRate, pointsEarned, shippingFee, finalAmount, refundedAmount, paymentMethod, status, note, createdAt, online,
                newItems, newReturns, newServices);
    }
}
