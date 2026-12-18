package com.monstaring.application.auth;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lưu phiên đăng nhập trong RAM: token -> Session.
 * Đơn giản, đủ cho đồ án. (Khởi động lại server thì phải đăng nhập lại.)
 * Muốn nâng cấp: thay bằng JWT hoặc lưu bảng sessions trong DB.
 */
public class SessionStore {

    private record Entry(Session session, Instant lastAccess) {}

    private final Map<String, Entry> store = new ConcurrentHashMap<>();
    private final Duration timeout;
    private final SecureRandom random = new SecureRandom();

    public SessionStore(Duration timeout) {
        this.timeout = timeout;
    }

    public Session create(int employeeId, String username, String fullName, com.monstaring.domain.model.Role role) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Session s = new Session(token, employeeId, username, fullName, role);
        store.put(token, new Entry(s, Instant.now()));
        return s;
    }

    public Optional<Session> find(String token) {
        Entry e = store.get(token);
        if (e == null) return Optional.empty();
        if (e.lastAccess().plus(timeout).isBefore(Instant.now())) {
            store.remove(token);
            return Optional.empty();
        }
        store.put(token, new Entry(e.session(), Instant.now())); // gia hạn khi còn dùng
        return Optional.of(e.session());
    }

    public void remove(String token) {
        store.remove(token);
    }

    /** Xóa mọi phiên của một nhân viên (khi bị khóa tài khoản). */
    public void removeByEmployee(int employeeId) {
        store.values().removeIf(e -> e.session().employeeId() == employeeId);
    }
}
