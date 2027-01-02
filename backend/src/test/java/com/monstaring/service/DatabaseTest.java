package com.monstaring.service;

import com.monstaring.db.Database;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Nền cho các test chạy trên PostgreSQL thật. Chỉ chạy khi có biến môi trường TEST_DB_URL
 * (vd. jdbc:postgresql://localhost:5432/pet_shop_db, cùng DB_USERNAME và DB_PASSWORD).
 * Mỗi lớp test tạo một schema riêng, để Flyway tạo bảng rồi nạp dữ liệu mẫu, xong thì xóa đi, không đụng tới các bảng đang có trong database đó.
 */
@NeedsDatabase
@SpringBootTest
@DirtiesContext
abstract class DatabaseTest {

    private static final String SCHEMA = "monstaring_test_" + ProcessHandle.current().pid();
    static final int PRODUCT = 1, OTHER_PRODUCT = 2, EMPLOYEE = 2;

    @Autowired Database db;

    @DynamicPropertySource
    static void useOwnSchema(DynamicPropertyRegistry registry) throws Exception {
        try (Connection c = connect()) {
            c.createStatement().execute("CREATE SCHEMA " + SCHEMA);
        }
        String url = System.getenv("TEST_DB_URL");
        registry.add("spring.datasource.url", () -> url + (url.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA);
        registry.add("demo-data", () -> "true");
        registry.add("demo-data-full", () -> "false");
        registry.add("shop.shipping-fee", () -> "25000");
        registry.add("shop.free-shipping-from", () -> "500000");
    }

    @AfterAll
    static void dropSchema() throws Exception {
        try (Connection c = connect()) {
            c.createStatement().execute("DROP SCHEMA " + SCHEMA + " CASCADE");
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(System.getenv("TEST_DB_URL"),
                System.getenv().getOrDefault("DB_USERNAME", "postgres"), System.getenv().getOrDefault("DB_PASSWORD", "postgres"));
    }

    @BeforeEach
    void reset() throws SQLException {
        execute("DELETE FROM orders");
        execute("DELETE FROM inventory_transactions");
        setStock(20);
        execute("DELETE FROM customers WHERE id > 3");
    }

    // ---------- Helper ----------

    void execute(String sql) throws SQLException {
        db.run(c -> c.createStatement().executeUpdate(sql));
    }

    /** Mọi sản phẩm về một lô không rõ giá nhập và hạn dùng, có đúng {@code quantity} món. */
    void setStock(int quantity) throws SQLException {
        db.tx(c -> {
            var st = c.createStatement();
            st.executeUpdate("DELETE FROM stock_batches");
            st.executeUpdate("DELETE FROM stock_receipts");
            st.executeUpdate("UPDATE products SET stock_quantity = " + quantity);
            return st.executeUpdate("INSERT INTO stock_batches (product_id, quantity, remaining) SELECT id, stock_quantity, stock_quantity FROM products WHERE stock_quantity > 0");
        });
    }

    int stock(int productId) throws SQLException {
        return number("SELECT stock_quantity FROM products WHERE id = " + productId);
    }

    int count(String table) throws SQLException {
        return number("SELECT count(*) FROM " + table);
    }

    int number(String sql) throws SQLException {
        return db.run(c -> {
            var rs = c.createStatement().executeQuery(sql);
            rs.next();
            return rs.getInt(1);
        });
    }
}
