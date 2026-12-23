package com.monstaring.model;

/**
 * Các bước của một đơn, theo đúng thứ tự. Hóa đơn bán tại quầy bắt đầu luôn ở PAID.
 * Đơn chỉ đi tới (được bỏ qua bước giữa) và hủy được ở mọi bước; đơn đã hủy thì không đổi nữa.
 */
public enum OrderStatus {
    PENDING("Chờ xác nhận"),
    CONFIRMED("Đã xác nhận"),
    SHIPPING("Đang giao"),
    PAID("Đã thanh toán"),
    CANCELLED("Đã hủy");

    /** Giá trị lọc: mọi đơn online chưa xong (PENDING, CONFIRMED, SHIPPING). */
    public static final String OPEN = "OPEN";

    private final String label;

    OrderStatus(String label) { this.label = label; }

    public String label() { return label; }

    /** Đơn online chưa xong, đang giữ hàng trong kho. */
    public boolean isOpen() { return this == PENDING || this == CONFIRMED || this == SHIPPING; }

    public boolean canBecome(OrderStatus next) { return next.ordinal() > ordinal(); }

    /** Nhãn tiếng Việt của trạng thái dạng chuỗi như trong API. */
    public static String labelOf(String status) { return valueOf(status).label; }

    public static boolean isOpen(String status) { return valueOf(status).isOpen(); }
}
