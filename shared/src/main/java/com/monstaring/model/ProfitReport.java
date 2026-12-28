package com.monstaring.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Lãi gộp của các hóa đơn đã thanh toán trong khoảng ngày. */
public record ProfitReport(LocalDate from, LocalDate to, Totals summary, List<Day> byDay, List<Item> byProduct) {

    /**
     * {@code revenue}: tiền hàng thực thu, đã trừ giảm giá và hàng trả, không gồm phí giao. {@code cost}: giá nhập lúc bán.
     * {@code unknownQuantity}: số món bán ra không rõ giá nhập; tiền của chúng có trong revenue nhưng không tính vào profit.
     */
    public record Totals(int quantity, BigDecimal revenue, BigDecimal cost, BigDecimal profit, int unknownQuantity) {}

    public record Day(LocalDate date, Totals totals) {}

    public record Item(Integer productId, String name, Totals totals) {}
}
