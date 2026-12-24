package com.monstaring.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.sql.SQLException;

/** Nhắc ngay khi khởi động nếu database còn thiếu file nâng cấp nào của đơn online. */
@Component
public class SchemaCheck implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaCheck.class);

    private final Database db;

    public SchemaCheck(Database db) { this.db = db; }

    @Override
    public void run(ApplicationArguments args) throws SQLException {
        warnIfMissing("online_orders", "order_id", "database/03_online_shop.sql");
        warnIfMissing("online_order_updates", "source_key", "database/04_delivery.sql");
    }

    private void warnIfMissing(String table, String column, String file) throws SQLException {
        boolean exists = db.run(c -> {
            try (var ps = c.prepareStatement(
                    "SELECT EXISTS (SELECT 1 FROM pg_attribute WHERE attrelid = to_regclass(?) AND attname = ?)")) {
                ps.setString(1, table);
                ps.setString(2, column);
                try (var rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getBoolean(1);
                }
            }
        });
        if (!exists) log.warn("Database chưa được nâng cấp cho đơn online, hãy chạy {}", file);
    }
}
