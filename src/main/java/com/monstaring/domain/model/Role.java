package com.monstaring.domain.model;

/**
 * Vai trò theo biểu đồ Use Case (quan hệ kế thừa):
 *   MANAGER  ⊇ CASHIER ⊇ ASSISTANT
 * Route khai báo quyền tối thiểu; role cao hơn tự động được phép.
 */
public enum Role {
    ASSISTANT(1),
    CASHIER(2),
    MANAGER(3);

    private final int level;

    Role(int level) { this.level = level; }

    public boolean atLeast(Role required) {
        return this.level >= required.level;
    }
}
