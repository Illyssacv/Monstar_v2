package com.monstaring.infrastructure.persistence;

import com.monstaring.application.port.TransactionManager;
import com.monstaring.domain.exception.BusinessException;
import com.monstaring.infrastructure.config.AppConfig;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.function.Supplier;

/**
 * Kết nối MySQL qua pool HikariCP + quản lý transaction.
 * Kết nối được gắn vào luồng hiện tại: mọi repository gọi trong {@link #inTransaction} dùng chung một kết nối,
 * nên tầng application không cần biết tới {@link Connection}.
 */
public final class Jdbc implements TransactionManager, AutoCloseable {

    @FunctionalInterface
    public interface SqlWork<T> {
        T apply(Connection c) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlVoid {
        void apply(Connection c) throws SQLException;
    }

    private final HikariDataSource dataSource;
    private final ThreadLocal<Connection> current = new ThreadLocal<>();

    public Jdbc(AppConfig config) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(config.get("db.url"));
        hc.setUsername(config.get("db.username"));
        hc.setPassword(config.getOrDefault("db.password", ""));
        hc.setMaximumPoolSize(config.getInt("db.pool-size"));
        hc.setPoolName("petshop-pool");
        this.dataSource = new HikariDataSource(hc);
    }

    /** Chạy với kết nối của transaction đang mở, hoặc mượn một kết nối (auto-commit) từ pool. */
    public <T> T call(SqlWork<T> work) {
        Connection bound = current.get();
        try {
            if (bound != null) return work.apply(bound);
            try (Connection c = dataSource.getConnection()) {
                current.set(c);
                return work.apply(c);
            } finally {
                current.remove();
            }
        } catch (SQLException e) {
            throw translate(e);
        }
    }

    public void run(SqlVoid work) {
        call(c -> {
            work.apply(c);
            return null;
        });
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        if (current.get() != null) return work.get(); // đã ở trong transaction: gộp chung
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            current.set(c);
            try {
                T result = work.get();
                c.commit();
                return result;
            } catch (RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                current.remove();
                c.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw translate(e);
        }
    }

    /** Chạy INSERT (prepare với Statement.RETURN_GENERATED_KEYS) và trả về id AUTO_INCREMENT vừa sinh. */
    static int insertId(PreparedStatement ps) throws SQLException {
        ps.executeUpdate();
        try (ResultSet keys = ps.getGeneratedKeys()) {
            if (!keys.next()) throw new SQLException("INSERT không trả về khóa tự sinh");
            return keys.getInt(1);
        }
    }

    /** Lỗi ràng buộc MySQL → thông báo nghiệp vụ; lỗi khác → lỗi hạ tầng. */
    static RuntimeException translate(SQLException e) {
        return switch (e.getErrorCode()) {
            case 1062 -> new BusinessException("Dữ liệu bị trùng (đã tồn tại).");
            case 1451 -> new BusinessException("Không thể xóa: dữ liệu đang được dùng ở nơi khác.");
            case 1452 -> new BusinessException("Dữ liệu liên kết không hợp lệ.");
            case 3819 -> new BusinessException("Giá trị không hợp lệ (vi phạm ràng buộc).");
            default -> new IllegalStateException("Lỗi cơ sở dữ liệu: " + e.getMessage(), e);
        };
    }

    @Override
    public void close() {
        dataSource.close();
    }
}
