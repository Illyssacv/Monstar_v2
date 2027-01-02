package com.monstaring.db;

import com.monstaring.dao.ProductImageDao;
import com.monstaring.security.PasswordHasher;
import com.monstaring.log.Log;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;

/**
 * Chuẩn bị database mới: nạp dữ liệu mẫu nếu bật {@code demo-data}, và bảo đảm luôn có một quản lý đăng nhập được.
 */
@Component
public class InitialData implements ApplicationRunner {

    private static final Log log = Log.of(InitialData.class);

    /**
     * 1 khi database mới chỉ có bộ mẫu nhỏ: đủ hóa đơn và tài khoản mẫu, chưa thêm món nào, chưa bán thật đơn nào.
     * Cửa hàng đã chạy thật mà quên tắt demo-data thì không bị chèn đơn giả vào doanh thu.
     */
    private static final String ONLY_SAMPLES = """
            SELECT count(*) FROM orders s WHERE s.code = 'HD-SAMPLE-0001'
              AND (SELECT count(*) FROM employees WHERE username IN ('manager01', 'cashier01', 'assistant01')) = 3
              AND NOT EXISTS (SELECT 1 FROM products WHERE barcode IS NULL OR barcode NOT BETWEEN '8935000000011' AND '8935000000080')
              AND NOT EXISTS (SELECT 1 FROM orders WHERE status = 'PAID' AND id <> s.id)
            """;

    private final Database db;
    private final ProductImageDao imageDao;
    private final boolean demoData, demoDataFull;

    public InitialData(Database db, ProductImageDao imageDao, @Value("${demo-data}") boolean demoData, @Value("${demo-data-full}") boolean demoDataFull) {
        this.db = db;
        this.imageDao = imageDao;
        this.demoData = demoData;
        this.demoDataFull = demoDataFull;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (demoData && count("SELECT count(*) FROM employees WHERE username <> 'online-shop'") == 0) {
            String sql = new ClassPathResource("db/demo-data.sql").getContentAsString(StandardCharsets.UTF_8);
            db.tx(c -> c.createStatement().execute(sql));
            log.warn("Đã nạp dữ liệu mẫu. Các tài khoản mẫu dùng mật khẩu công khai, chỉ dùng để thử, không dùng cho cửa hàng thật");
        }
        if (demoData && demoDataFull && count(ONLY_SAMPLES) == 1) {
            loadFullDemo();
            log.warn("Đã nạp thêm dữ liệu mẫu để trình diễn: hàng, ảnh, khách, đơn và lịch hẹn");
        }
        if (count("SELECT count(*) FROM employees WHERE role = 'MANAGER' AND status = 'ACTIVE'") == 0) createFirstManager();
    }

    /** Dữ liệu và ảnh vào cùng một transaction, nên lỗi giữa chừng thì lần chạy sau nạp lại được từ đầu. */
    private void loadFullDemo() throws Exception {
        String sql = new ClassPathResource("db/demo-full.sql").getContentAsString(StandardCharsets.UTF_8);
        Map<String, byte[]> images = new TreeMap<>();      // barcode → JPEG
        for (Resource r : new PathMatchingResourcePatternResolver().getResources("classpath:db/demo-images/*.jpg")) {
            images.put(r.getFilename().replace(".jpg", ""), r.getContentAsByteArray());
        }
        db.tx(c -> {
            c.createStatement().execute(sql);
            try (var ps = c.prepareStatement("SELECT id FROM products p WHERE barcode = ? AND NOT EXISTS (SELECT 1 FROM product_images i WHERE i.product_id = p.id)")) {
                for (var image : images.entrySet()) {
                    ps.setString(1, image.getKey());
                    try (var rs = ps.executeQuery()) {
                        if (rs.next()) imageDao.insert(c, rs.getInt(1), 0, image.getValue());
                    }
                }
            }
            return null;
        });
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
