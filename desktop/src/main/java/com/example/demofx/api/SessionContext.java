package com.example.demofx.api;

import com.monstaring.dto.LoginResponse;
import com.monstaring.model.Role;

/**
 * Lưu giữ trạng thái phiên đăng nhập hiện tại của ứng dụng JavaFX (API client + thông tin người dùng).
 */
public final class SessionContext {

    private final ApiClient api;
    private final LiveUpdates live;
    private LoginResponse user;

    /**
     * Khởi tạo context phiên gắn với một {@link ApiClient}.
     *
     * @param api client HTTP dùng chung cho toàn ứng dụng
     */
    public SessionContext(ApiClient api) {
        this.api = api;
        this.live = new LiveUpdates(api);
    }

    /** @return nguồn tin để màn hình tự tải lại khi máy khác vừa đổi dữ liệu */
    public LiveUpdates live() {
        return live;
    }

    /** @return {@link ApiClient} dùng để gọi REST API */
    public ApiClient api() {
        return api;
    }

    /** @return thông tin tài khoản đang đăng nhập, hoặc {@code null} nếu chưa đăng nhập */
    public LoginResponse user() {
        return user;
    }

    /**
     * Lưu thông tin đăng nhập và gắn Bearer token vào {@link ApiClient}.
     *
     * @param login kết quả trả về từ {@code POST /api/auth/login}
     */
    public void setSession(LoginResponse login) {
        this.api.setToken(login.token());
        this.user = login;
        this.live.start();
    }

    /** Xóa token và thông tin người dùng khi đăng xuất hoặc hết phiên. */
    public void clear() {
        this.live.stop();
        this.api.setToken(null);
        this.user = null;
    }

    /**
     * Kiểm tra người dùng hiện tại có đạt quyền tối thiểu {@code minRole} hay không.
     *
     * @param minRole vai trò tối thiểu yêu cầu
     * @return {@code true} nếu đã đăng nhập và vai trò thỏa mãn {@link Role#atLeast(Role)}
     */
    public boolean can(Role minRole) {
        return user != null && user.role() != null && user.role().atLeast(minRole);
    }

    /**
     * Chuyển {@link Role} sang nhãn hiển thị tiếng Việt.
     *
     * @param role vai trò nhân viên
     * @return nhãn tiếng Việt ({@code Quản lý}, {@code Thu ngân}, {@code Phụ việc})
     */
    public static String roleLabel(Role role) {
        if (role == null) return "";
        return switch (role) {
            case MANAGER -> "Quản lý";
            case CASHIER -> "Thu ngân";
            case ASSISTANT -> "Phụ việc";
        };
    }
}
