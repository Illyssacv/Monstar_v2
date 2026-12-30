package com.monstaring.db;

import com.monstaring.security.PasswordHasher;
import com.monstaring.log.Log;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Base64;

/**
 * Chuẩn bị database mới: nạp dữ liệu mẫu nếu bật {@code demo-data}, và bảo đảm luôn có một quản lý đăng nhập được.
 */
@Component
public class InitialData implements ApplicationRunner {

    private static final Log log = Log.of(InitialData.class);

    private final Database db;
    private final boolean demoData;

    public InitialData(Database db, @Value("${demo-data}") boolean demoData) {
        this.db = db;
        this.demoData = demoData;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (demoData && count("SELECT count(*) FROM employees WHERE username <> 'online-shop'") == 0) {
            String sql = new ClassPathResource("db/demo-data.sql").getContentAsString(StandardCharsets.UTF_8);
            db.tx(c -> c.createStatement().execute(sql));
            log.warn("Đã nạp dữ liệu mẫu. Các tài khoản mẫu dùng mật khẩu công khai, chỉ dùng để thử, không dùng cho cửa hàng thật");
        }
        if (count("SELECT count(*) FROM employees WHERE role = 'MANAGER' AND status = 'ACTIVE'") == 0) createFirstManager();
    }

    /** Mật khẩu ngẫu nhiên chỉ hiện một lần ở đây, và phải đổi ngay lần đăng nhập đầu. */
    private void createFirstManager() throws SQLException {
        byte[] bytes = new byte[12];
        new SecureRandom().nextBytes(bytes);
        String password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String username = count("SELECT count(*) FROM employees WHERE username = 'admin'") == 0 ? "admin"
                : "admin-" + Long.toString(System.currentTimeMillis(), 36);
        db.run(c -> insertManager(c, username, PasswordHasher.hash(password)));
        log.info("Đã tạo tài khoản quản lý đầu tiên: {}", username);
        // In thẳng ra màn hình, không qua logger, để mật khẩu không nằm lại trong file log
        System.out.printf("""

                =====================================================
                 Chưa có quản lý nào, đã tạo tài khoản đầu tiên:
                   Tên đăng nhập: %s
                   Mật khẩu:      %s
                 Bạn sẽ được yêu cầu đổi mật khẩu khi đăng nhập.
                =====================================================%n""", username, password);
    }

    private static int insertManager(Connection c, String username, String hash) throws SQLException {
        String sql = """
                INSERT INTO employees (full_name, username, password_hash, role, must_change_password)
                VALUES ('Quản lý', ?, ?, 'MANAGER', TRUE)
                """;
        try (var ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, hash);
            return ps.executeUpdate();
        }
    }

    private int count(String sql) throws SQLException {
        return db.run(c -> {
            try (var st = c.createStatement(); var rs = st.executeQuery(sql)) {
                rs.next();
                return rs.getInt(1);
            }
        });
    }
}
