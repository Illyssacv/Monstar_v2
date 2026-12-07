package com.example.demofx.api;

import com.monstaring.dto.LoginResponse;
import com.monstaring.model.Role;

public final class SessionContext {

    private final ApiClient api;
    private LoginResponse user;

    public SessionContext(ApiClient api) {
        this.api = api;
    }

    public ApiClient api() {
        return api;
    }

    public LoginResponse user() {
        return user;
    }

    public void setSession(LoginResponse login) {
        this.api.setToken(login.token());
        this.user = login;
    }

    public void clear() {
        this.api.setToken(null);
        this.user = null;
    }

    public boolean can(Role minRole) {
        return user != null && user.role() != null && user.role().atLeast(minRole);
    }

    public static String roleLabel(Role role) {
        if (role == null) return "";
        return switch (role) {
            case MANAGER -> "Quản lý";
            case CASHIER -> "Thu ngân";
            case ASSISTANT -> "Phụ việc";
        };
    }
}
