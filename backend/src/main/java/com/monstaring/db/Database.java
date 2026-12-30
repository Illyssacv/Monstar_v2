package com.monstaring.db;

import com.monstaring.log.Log;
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

    private static final Log log = Log.of(Database.class);

    private final DataSource dataSource;

    public Database(DataSource dataSource) { this.dataSource = dataSource; }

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
                log.debug("Hủy transaction vì {}", e.toString());
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }
}
