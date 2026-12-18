package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;
import com.monstaring.application.port.*;
import com.monstaring.application.dto.InventoryRequest;
import com.monstaring.domain.model.InventoryTransaction;
import com.monstaring.domain.model.Product;

import java.util.List;

/** UC-08 Inventory Stock Management: nhập / xuất / điều chỉnh, luôn ghi lịch sử. */
public class InventoryService {

    private final TransactionManager tx;
    private final ProductRepository productRepo;
    private final InventoryRepository inventoryRepo;

    public InventoryService(ProductRepository productRepo, InventoryRepository inventoryRepo, TransactionManager tx) {
        this.tx = tx;
        this.productRepo = productRepo;
        this.inventoryRepo = inventoryRepo;
    }

    public Product adjust(InventoryRequest r, int employeeId) {
        int productId = Validate.required(r.productId(), "Sản phẩm");
        String type = Validate.oneOf(r.type(), "Loại phiếu", "IMPORT", "EXPORT", "ADJUST");
        Integer qty = Validate.required(r.quantity(), "Số lượng");
        if (qty == 0 || (!"ADJUST".equals(type) && qty < 0)) throw BusinessException.badRequest("Số lượng không hợp lệ");

        // IMPORT: +qty | EXPORT: -qty | ADJUST: qty có thể âm hoặc dương (kiểm kê)
        int delta = switch (type) {
            case "IMPORT" -> qty;
            case "EXPORT" -> -qty;
            default -> qty;
        };

        tx.inTransaction(() -> {
            if (productRepo.changeStock(productId, delta) == null) {
                throw BusinessException.conflict("Không đủ tồn kho hoặc sản phẩm không tồn tại");
            }
            inventoryRepo.insert(productId, employeeId, type, delta, r.note());
            return null;
        });
        return productRepo.findById(productId).orElseThrow();
    }

    public List<InventoryTransaction> history(Integer productId) {
        return inventoryRepo.findRecent(productId, 200);
    }
}
