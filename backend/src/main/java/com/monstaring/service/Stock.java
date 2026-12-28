package com.monstaring.service;

import com.monstaring.dao.BatchDao;
import com.monstaring.dao.InventoryDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.http.ApiException;
import com.monstaring.model.Batch;
import com.monstaring.model.OrderItem;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/**
 * Nơi duy nhất đổi tồn kho, để số lượng của sản phẩm, của các lô và lịch sử kho luôn đi cùng nhau. Mọi hàm chạy trong
 * transaction của nơi gọi, luôn đổi products trước (khóa dòng sản phẩm) rồi mới tới các lô.
 */
@Component
class Stock {

    private final ProductDao productDao;
    private final BatchDao batchDao;
    private final InventoryDao inventoryDao;

    Stock(ProductDao productDao, BatchDao batchDao, InventoryDao inventoryDao) {
        this.productDao = productDao;
        this.batchDao = batchDao;
        this.inventoryDao = inventoryDao;
    }

    /**
     * Giữ hàng để bán. Sau khi có mã hóa đơn thì phải gọi tiếp {@link #recordSale}.
     *
     * @return giá bán lúc này
     */
    BigDecimal reserve(Connection c, int productId, int quantity) throws SQLException {
        BigDecimal price = productDao.changeStock(c, productId, -quantity);
        if (price == null) {
            throw ApiException.conflict("Không đủ tồn kho: " + productDao.findById(c, productId)
                    .map(p -> p.name() + " (còn " + p.sellableQuantity() + ")").orElse("#" + productId));
        }
        return price;
    }

    /** Lấy hàng đã giữ ra khỏi các lô, gần hết hạn trước và bỏ qua lô đã hết hạn, rồi ghi giá nhập lúc này vào hóa đơn. */
    void recordSale(Connection c, int orderId, OrderItem item, int employeeId) throws SQLException {
        int left = item.quantity();
        for (Batch b : batchDao.findSellable(c, item.productId())) {
            int n = Math.min(left, b.remaining());
            batchDao.changeRemaining(c, b.id(), -n);
            batchDao.insertUse(c, orderId, b, n);
            left -= n;
            if (left == 0) break;
        }
        if (left > 0) {
            String name = productDao.findById(c, item.productId()).orElseThrow().name();
            throw ApiException.conflict("Không đủ tồn kho: " + name + " (còn " + (item.quantity() - left) + ", số khác đã hết hạn)");
        }
        inventoryDao.insert(c, item.productId(), employeeId, "SALE", -item.quantity(), "Hóa đơn #" + orderId);
    }

    /** Khách trả hàng hoặc hủy hóa đơn: hàng về đúng các lô đã lấy. Hóa đơn cũ chưa ghi lô thì thành một lô không rõ giá nhập. */
    void giveBack(Connection c, int orderId, int productId, int quantity, int employeeId, String note) throws SQLException {
        if (quantity == 0) return;
        productDao.restock(c, productId, quantity);
        int left = quantity;
        for (BatchDao.Use use : batchDao.findUses(c, orderId, productId)) {
            int n = Math.min(left, use.left());
            batchDao.changeRemaining(c, use.batchId(), n);
            batchDao.addReturned(c, orderId, productId, use.batchId(), n);
            left -= n;
            if (left == 0) break;
        }
        if (left > 0) batchDao.insert(c, productId, null, null, null, null, left);
        inventoryDao.insert(c, productId, employeeId, "ADJUST", quantity, note);
    }

    /** Nhập một lô mới. */
    void receive(Connection c, int productId, Integer receiptId, String batchCode, LocalDate expiresOn, BigDecimal unitCost, int quantity,
                 int employeeId, String note) throws SQLException {
        change(c, productId, quantity);
        batchDao.insert(c, productId, receiptId, batchCode, expiresOn, unitCost, quantity);
        inventoryDao.insert(c, productId, employeeId, "IMPORT", quantity, note);
    }

    /** Xuất kho hoặc kiểm kê. {@code batchId} null: bớt thì lấy lô gần hết hạn trước, thêm thì cộng vào lô mới nhất. */
    void adjust(Connection c, int productId, Integer batchId, String type, int delta, int employeeId, String note) throws SQLException {
        change(c, productId, delta);
        List<Batch> batches = batchDao.findRemaining(c, productId);
        if (batchId != null) {
            Batch b = batchDao.findById(c, batchId).filter(x -> x.productId() == productId)
                    .orElseThrow(() -> ApiException.badRequest("Lô hàng không thuộc sản phẩm này"));
            if (!batchDao.changeRemaining(c, b.id(), delta)) throw ApiException.conflict("Lô này chỉ còn " + b.remaining());
        } else if (delta > 0) {
            Batch newest = batches.stream().reduce((a, b) -> a.id() > b.id() ? a : b).orElse(null);
            if (newest == null) batchDao.insert(c, productId, null, null, null, null, delta);
            else batchDao.changeRemaining(c, newest.id(), delta);
        } else {
            int left = -delta;
            for (Batch b : batches) {
                int n = Math.min(left, b.remaining());
                batchDao.changeRemaining(c, b.id(), -n);
                left -= n;
                if (left == 0) break;
            }
        }
        inventoryDao.insert(c, productId, employeeId, type, delta, note);
    }

    /** Hủy một dòng phiếu nhập, chỉ khi lô còn nguyên. */
    void cancelReceived(Connection c, Batch b, int employeeId, String note) throws SQLException {
        productDao.restock(c, b.productId(), 0);     // khóa sản phẩm trước rồi mới đọc số còn lại của lô
        int remaining = batchDao.findById(c, b.id()).orElseThrow().remaining();
        if (remaining != b.quantity()) {
            throw ApiException.conflict(b.productName() + " của phiếu này đã bán hoặc xuất bớt, không hủy phiếu được. Hãy sửa giá ở lô hàng hoặc lập phiếu kiểm kê");
        }
        productDao.restock(c, b.productId(), -b.quantity());
        batchDao.changeRemaining(c, b.id(), -b.quantity());
        inventoryDao.insert(c, b.productId(), employeeId, "ADJUST", -b.quantity(), note);
    }

    private void change(Connection c, int productId, int delta) throws SQLException {
        if (productDao.changeStock(c, productId, delta) == null) throw ApiException.conflict("Không đủ tồn kho hoặc sản phẩm không tồn tại");
    }
}
