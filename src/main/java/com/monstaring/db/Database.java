package com.monstaring.db;

import com.monstaring.config.AppConfig;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Quản lý kết nối PostgreSQL (qua pool HikariCP) và transaction.
 *
 * Cách dùng trong Service:
 *   Database.run(conn -> productDao.findAll(conn));          // 1 kết nối, auto-commit
 *   Database.tx(conn -> { ...nhiều câu lệnh... return x; });  // transaction: lỗi là rollback
 */
public final class Database {

    private static HikariDataSource dataSource;

    private Database() {}

    @FunctionalInterface
    public interface SqlWork<T> {
        T apply(Connection conn) throws SQLException;
    }

    public static void init(AppConfig config) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(config.get("db.url"));
        hc.setUsername(config.get("db.username"));
        hc.setPassword(config.get("db.password"));
        hc.setMaximumPoolSize(config.getInt("db.pool-size"));
        hc.setPoolName("petshop-pool");
        dataSource = new HikariDataSource(hc);
    }

    public static Connection getConnection() throws SQLException {
        if (dataSource == null) throw new IllegalStateException("Database chưa được init()");
        return dataSource.getConnection();
    }

    /** Chạy với một kết nối thường (auto-commit). */
    public static <T> T run(SqlWork<T> work) throws SQLException {
        try (Connection conn = getConnection()) {
            return work.apply(conn);
        }
    }

    /** Chạy trong transaction: thành công thì commit, có exception thì rollback. */
    public static <T> T tx(SqlWork<T> work) throws SQLException {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.apply(conn);
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public static void close() {
        if (dataSource != null) dataSource.close();
    }
}
