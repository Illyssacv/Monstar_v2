package com.monstaring.model;

/** Bộ phận: nhân viên lo việc gì, một người có thể thuộc nhiều bộ phận. Không cấp thêm quyền, quyền nằm ở {@link Role}. */
public enum Department {
    SALES("Bán hàng"),
    ONLINE("Đơn online"),
    PACKING("Đóng gói"),
    STOCK("Kiểm kho"),
    DELIVERY("Giao hàng"),
    GROOMING("Chăm sóc thú cưng");

    private final String label;

    Department(String label) { this.label = label; }

    public String label() { return label; }
}
