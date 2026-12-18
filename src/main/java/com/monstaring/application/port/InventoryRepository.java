package com.monstaring.application.port;

import com.monstaring.domain.model.InventoryTransaction;
import java.util.List;

/** Cổng truy cập dữ liệu; hiện thực: infrastructure.persistence.JdbcInventoryRepository. */
public interface InventoryRepository {

    void insert(int productId, int employeeId, String type, int quantity, String note);
    List<InventoryTransaction> findRecent(Integer productId, int limit);
}
