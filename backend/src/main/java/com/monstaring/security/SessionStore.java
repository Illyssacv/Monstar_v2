package com.monstaring.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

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
@Component
public class SessionStore {

    private record Entry(Session session, Instant lastAccess) {}

    private final Map<String, Entry> store = new ConcurrentHashMap<>();
    private final Duration timeout;
    private final SecureRandom random = new SecureRandom();

    public SessionStore(@Value("${session.timeout-minutes}") long timeoutMinutes) {
        this.timeout = Duration.ofMinutes(timeoutMinutes);
    }

    public Session create(int employeeId, String username, String fullName, com.monstaring.model.Role role,
                          boolean mustChangePassword) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Session s = new Session(token, employeeId, username, fullName, role, mustChangePassword);
        store.put(token, new Entry(s, Instant.now()));
        return s;
    }

    public Optional<Session> find(String token) {
        // Kiểm tra và gia hạn trong một bước, để phiên vừa bị thu hồi không bị ghi trở lại
        Entry e = store.computeIfPresent(token, (t, old) -> {
            Instant now = Instant.now();
            return old.lastAccess().plus(timeout).isBefore(now) ? null : new Entry(old.session(), now);
        });
        return Optional.ofNullable(e).map(Entry::session);
    }

    /** Kiểm tra mà không gia hạn, để kết nối chạy nền không giữ phiên sống mãi. */
    public boolean isActive(String token) {
        Entry e = store.get(token);
        return e != null && !e.lastAccess().plus(timeout).isBefore(Instant.now());
    }

    /** Mở lại đủ quyền cho phiên sau khi đã đổi mật khẩu. */
    public void passwordChanged(String token) {
        store.computeIfPresent(token, (t, e) -> new Entry(e.session().withPasswordChanged(), e.lastAccess()));
    }

    public void remove(String token) {
        store.remove(token);
    }

    /** Xóa mọi phiên của một nhân viên (khi bị khóa tài khoản). */
    public void removeByEmployee(int employeeId) {
        removeByEmployeeExcept(employeeId, null);
    }

    /** Như trên nhưng giữ lại một phiên (người đang tự đổi mật khẩu của mình). */
    public void removeByEmployeeExcept(int employeeId, String keepToken) {
        store.values().removeIf(e -> e.session().employeeId() == employeeId && !e.session().token().equals(keepToken));
    }
}
