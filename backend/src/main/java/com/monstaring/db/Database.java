package com.monstaring.db;

import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Chạy câu lệnh và transaction trên pool HikariCP do Spring Boot tạo.
 *
 * Cách dùng trong Service:
 *   db.run(conn -> productDao.findAll(conn));          // 1 kết nối, auto-commit
 *   db.tx(conn -> { ...nhiều câu lệnh... return x; });  // transaction: lỗi là rollback
 */
@Component
public class Database {

    private final DataSource dataSource;

    /** Thử kết nối ngay khi khởi động để báo lỗi cấu hình rõ ràng, thay vì đợi tới request đầu tiên. */
    public Database(DataSource dataSource) {
        this.dataSource = dataSource;
        try (Connection ignored = dataSource.getConnection()) {
            // kết nối được là đủ
        } catch (SQLException e) {
            throw new IllegalStateException("Không kết nối được PostgreSQL. Kiểm tra PostgreSQL đã chạy chưa và các "
                    + "giá trị db.url, db.username, db.password trong application.properties: " + e.getMessage(), e);
        }
    }

    @FunctionalInterface
    public interface SqlWork<T> {
        T apply(Connection conn) throws SQLException;
    }

    /** Chạy với một kết nối thường (auto-commit). */
    public <T> T run(SqlWork<T> work) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            return work.apply(conn);
        }
    }

    /** Chạy trong transaction: thành công thì commit, có exception thì rollback. */
    public <T> T tx(SqlWork<T> work) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.apply(conn);
                conn.commit();
                return result;
            } catch (Throwable e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }
}
