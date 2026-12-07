package com.monstaring.service;

import com.monstaring.dao.InventoryDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.db.Database;
import com.monstaring.dto.InventoryRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.InventoryTransaction;
import com.monstaring.model.Product;

import java.sql.SQLException;
import java.util.List;

/** UC-08 Inventory Stock Management: nhập / xuất / điều chỉnh, luôn ghi lịch sử. */
public class InventoryService {

    private final ProductDao productDao;
    private final InventoryDao inventoryDao;

    public InventoryService(ProductDao productDao, InventoryDao inventoryDao) {
        this.productDao = productDao;
        this.inventoryDao = inventoryDao;
    }

    public Product adjust(InventoryRequest r, int employeeId) throws SQLException {
        int productId = Validate.required(r.productId(), "Sản phẩm");
        String type = Validate.oneOf(r.type(), "Loại phiếu", "IMPORT", "EXPORT", "ADJUST");
        Integer qty = Validate.required(r.quantity(), "Số lượng");
        if (qty == 0 || (!"ADJUST".equals(type) && qty < 0)) throw ApiException.badRequest("Số lượng không hợp lệ");

        // IMPORT: +qty | EXPORT: -qty | ADJUST: qty có thể âm hoặc dương (kiểm kê)
        int delta = switch (type) {
            case "IMPORT" -> qty;
            case "EXPORT" -> -qty;
            default -> qty;
        };

        Database.tx(c -> {
            if (productDao.changeStock(c, productId, delta) == null) {
                throw ApiException.conflict("Không đủ tồn kho hoặc sản phẩm không tồn tại");
            }
            inventoryDao.insert(c, productId, employeeId, type, delta, r.note());
            return null;
        });
        return Database.run(c -> productDao.findById(c, productId)).orElseThrow();
    }

    public List<InventoryTransaction> history(Integer productId) throws SQLException {
        return Database.run(c -> inventoryDao.findRecent(c, productId, 200));
    }
}
