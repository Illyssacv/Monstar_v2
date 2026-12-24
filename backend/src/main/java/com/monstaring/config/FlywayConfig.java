package com.monstaring.config;

import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.sql.Connection;
import java.sql.SQLException;

/** Thử kết nối trước khi nâng cấp database, để báo lỗi cấu hình bằng câu dễ hiểu. */
@Configuration
public class FlywayConfig {

    @Bean
    FlywayMigrationStrategy migrate() {
        return flyway -> {
            try (Connection ignored = flyway.getConfiguration().getDataSource().getConnection()) {
                // kết nối được là đủ
            } catch (SQLException e) {
                throw new IllegalStateException("Không kết nối được PostgreSQL. Kiểm tra PostgreSQL đã chạy chưa và các "
                        + "giá trị db.url, db.username, db.password trong application.properties: " + e.getMessage(), e);
            }
            flyway.migrate();
        };
    }
}
