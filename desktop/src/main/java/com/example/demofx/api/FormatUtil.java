package com.example.demofx.api;

import com.monstaring.model.Order;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Tiện ích định dạng tiền tệ VND và ngày giờ theo chuẩn hiển thị tiếng Việt cho giao diện JavaFX.
 */
public final class FormatUtil {

    private static final Locale VI_VN = Locale.of("vi", "VN");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
            .withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private FormatUtil() {}

    public static String money(BigDecimal amount) {
        if (amount == null) return "0 đ";
        NumberFormat nf = NumberFormat.getNumberInstance(VI_VN);
        nf.setMaximumFractionDigits(0);
        return nf.format(amount) + " đ";
    }

    public static String money(long amount) {
        return money(BigDecimal.valueOf(amount));
    }

    /**
     * Đọc số tiền VND người dùng gõ: "50000", "50.000", "50,000" hay "50 000" đều là năm mươi nghìn.
     *
     * @return số tiền, hoặc {@code null} nếu không đọc được (VND không có số lẻ nên "50.5" là sai)
     */
    public static BigDecimal parseMoney(String text) {
        String t = text == null ? "" : text.trim();
        if (!t.matches("\\d+|\\d{1,3}([., ])\\d{3}(\\1\\d{3})*")) return null;
        return new BigDecimal(t.replaceAll("[., ]", ""));
    }

    public static String paymentLabel(String method) {
        return switch (method) {
            case "CASH" -> "Tiền mặt";
            case "QR" -> "Chuyển khoản QR";
            case "CARD" -> "Thẻ";
            default -> method;
        };
    }

    /** Các khoản giảm của hóa đơn theo tên, bỏ khoản bằng 0. */
    public static Map<String, BigDecimal> discounts(Order o) {
        Map<String, BigDecimal> rows = new LinkedHashMap<>();
        rows.put("Mã " + o.voucherCode(), o.voucherDiscount());
        rows.put("Đổi " + o.pointsUsed() + " điểm", o.pointsDiscount());
        rows.put("Giảm giá", o.manualDiscount());
        rows.values().removeIf(amount -> amount.signum() == 0);
        return rows;
    }

    public static String refundLabel(String method) { return "CASH".equals(method) ? "Tiền mặt" : "Chuyển khoản"; }

    /** Chênh lệch tiền mặt khi chốt ca: "khớp", "thừa 5.000 đ" hoặc "thiếu 5.000 đ". */
    public static String difference(BigDecimal amount) {
        return amount.signum() == 0 ? "khớp" : (amount.signum() > 0 ? "thừa " : "thiếu ") + money(amount.abs());
    }

    public static String dateTime(Instant instant) {
        return instant == null ? "" : DT_FMT.format(instant);
    }

    public static String dateTime(OffsetDateTime odt) {
        return odt == null ? "" : DT_FMT.format(odt.toInstant());
    }

    public static String time(Instant instant) {
        return instant == null ? "—" : TIME_FMT.format(instant);
    }

    public static String time(OffsetDateTime odt) {
        return odt == null ? "—" : TIME_FMT.format(odt.toInstant());
    }

    public static String time(LocalTime time) {
        return time == null ? "" : time.format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    public static String date(LocalDate date) {
        return date == null ? "" : DATE_FMT.format(date);
    }

    public static String isoDate(LocalDate date) {
        return date == null ? "" : date.toString();
    }
}
