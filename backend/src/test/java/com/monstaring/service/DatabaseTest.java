package com.monstaring.service;

import com.monstaring.db.Database;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

/**
 * Nền cho các test chạy trên PostgreSQL thật. Chỉ chạy khi có biến môi trường TEST_DB_URL
 * (vd. jdbc:postgresql://localhost:5432/pet_shop_db, cùng DB_USERNAME và DB_PASSWORD).
 * Mỗi lớp test tạo một schema riêng rồi xóa đi, không đụng tới các bảng đang có trong database đó.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:postgresql:.+")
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
            c.createStatement().execute("SET search_path TO " + SCHEMA);
            for (String file : List.of("01_schema.sql", "02_seed.sql", "03_online_shop.sql", "04_delivery.sql")) {
                c.createStatement().execute(Files.readString(Path.of("../database", file)));
            }
        }
        String url = System.getenv("TEST_DB_URL");
        registry.add("spring.datasource.url", () -> url + (url.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA);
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
        execute("UPDATE products SET stock_quantity = 20");
        execute("DELETE FROM customers WHERE id > 3");
    }

    // ---------- Helper ----------

    void execute(String sql) throws SQLException {
        db.run(c -> c.createStatement().executeUpdate(sql));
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
