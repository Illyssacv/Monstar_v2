package com.monstaring.model;

/**
 * Vai trò theo biểu đồ Use Case (quan hệ kế thừa):
 *   MANAGER  ⊇ CASHIER ⊇ ASSISTANT
 * Route khai báo quyền tối thiểu; role cao hơn tự động được phép.
 */
public enum Role {
    ASSISTANT(1, "Phụ việc"),
    CASHIER(2, "Thu ngân"),
    MANAGER(3, "Quản lý");

    private final int level;
    private final String label;

    Role(int level, String label) {
        this.level = level;
        this.label = label;
    }

    public String label() { return label; }

    public boolean atLeast(Role required) {
        return this.level >= required.level;
    }
}
