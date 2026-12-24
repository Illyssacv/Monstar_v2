package com.monstaring.service;

import com.monstaring.dao.InventoryDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.db.Database;
import com.monstaring.dto.InventoryRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.InventoryTransaction;
import com.monstaring.model.Product;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.List;

/** UC-08 Inventory Stock Management: nhập / xuất / điều chỉnh, luôn ghi lịch sử. */
@Service
public class InventoryService {

    private final Database db;
    private final LiveUpdates live;
    private final ProductDao productDao;
    private final InventoryDao inventoryDao;
    private final Audit audit;

    public InventoryService(Database db, LiveUpdates live, ProductDao productDao, InventoryDao inventoryDao, Audit audit) {
        this.db = db;
        this.live = live;
        this.productDao = productDao;
        this.inventoryDao = inventoryDao;
        this.audit = audit;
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

        db.tx(c -> {
            if (productDao.changeStock(c, productId, delta) == null) {
                throw ApiException.conflict("Không đủ tồn kho hoặc sản phẩm không tồn tại");
            }
            inventoryDao.insert(c, productId, employeeId, type, delta, r.note());
            String action = switch (type) {
                case "IMPORT" -> "Nhập kho";
                case "EXPORT" -> "Xuất kho";
                default -> "Điều chỉnh kho";
            };
            Product p = productDao.findById(c, productId).orElseThrow();
            audit.record(c, action, p.name(), "%+d, còn %d%s".formatted(delta, p.stockQuantity(),
                    r.note() == null || r.note().isBlank() ? "" : " – " + r.note().trim()));
            return null;
        });
        live.publish(Topic.PRODUCTS);
        return db.run(c -> productDao.findById(c, productId)).orElseThrow();
    }

    public List<InventoryTransaction> history(Integer productId) throws SQLException {
        return db.run(c -> inventoryDao.findRecent(c, productId, 200));
    }
}
