package com.monstaring.service;

import com.monstaring.log.Log;
import com.monstaring.dao.BatchDao;
import com.monstaring.dao.InventoryDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.dao.ReceiptDao;
import com.monstaring.dao.SupplierDao;
import com.monstaring.db.Database;
import com.monstaring.dto.BatchRequest;
import com.monstaring.dto.InventoryRequest;
import com.monstaring.dto.ReceiptRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.Batch;
import com.monstaring.model.InventoryTransaction;
import com.monstaring.model.Product;
import com.monstaring.model.Receipt;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/** UC-08 Inventory Stock Management: phiếu nhập, xuất / điều chỉnh, lô hàng; luôn ghi lịch sử. */
@Service
public class InventoryService {

    private static final Log log = Log.of(InventoryService.class);

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_LINES = 200;

    private final Database db;
    private final LiveUpdates live;
    private final Stock stock;
    private final ProductDao productDao;
    private final InventoryDao inventoryDao;
    private final BatchDao batchDao;
    private final ReceiptDao receiptDao;
    private final SupplierDao supplierDao;
    private final Audit audit;
    private final RecentRequests<Receipt> recentReceipts = new RecentRequests<>(Duration.ofMinutes(15));

    public InventoryService(Database db, LiveUpdates live, Stock stock, ProductDao productDao, InventoryDao inventoryDao, BatchDao batchDao,
                            ReceiptDao receiptDao, SupplierDao supplierDao, Audit audit) {
        this.db = db;
        this.live = live;
        this.stock = stock;
        this.productDao = productDao;
        this.inventoryDao = inventoryDao;
        this.batchDao = batchDao;
        this.receiptDao = receiptDao;
        this.supplierDao = supplierDao;
        this.audit = audit;
    }

    public Product adjust(InventoryRequest r, int employeeId) throws SQLException {
        int productId = Validate.required(r.productId(), "Sản phẩm");
        String type = Validate.oneOf(r.type(), "Loại phiếu", "IMPORT", "EXPORT", "ADJUST");
        int qty = Validate.required(r.quantity(), "Số lượng");
        if (qty == 0 || (!"ADJUST".equals(type) && qty < 0)) throw ApiException.badRequest("Số lượng không hợp lệ");
        String note = Validate.maxLength(Validate.trimToNull(r.note()), "Ghi chú", 255);
        boolean importing = "IMPORT".equals(type);
        if (importing) {
            if (r.unitCost() != null) Validate.nonNegative(r.unitCost(), "Giá nhập");
            requireNotExpired(r.expiresOn());
        }
        // EXPORT: -qty | ADJUST: qty có thể âm hoặc dương (kiểm kê)
        int delta = "EXPORT".equals(type) ? -qty : qty;

        db.tx(c -> {
            if (importing) stock.receive(c, productId, null, null, r.expiresOn(), r.unitCost(), qty, employeeId, note);
            else stock.adjust(c, productId, r.batchId(), type, delta, employeeId, note);
            String action = switch (type) {
                case "IMPORT" -> "Nhập kho";
                case "EXPORT" -> "Xuất kho";
                default -> "Điều chỉnh kho";
            };
            Product p = productDao.findById(c, productId).orElseThrow();
            audit.record(c, action, p.name(), "%+d, còn %d%s".formatted(delta, p.stockQuantity(), note == null ? "" : " – " + note));
            return null;
        });
        live.publish(Topic.PRODUCTS);
        return db.run(c -> productDao.findById(c, productId)).orElseThrow();
    }

    public List<InventoryTransaction> history(Integer productId) throws SQLException {
        return db.run(c -> inventoryDao.findRecent(c, productId, 200));
    }

    // ---------- Lô hàng ----------

    public List<Batch> batches(Integer productId) throws SQLException {
        return db.run(c -> batchDao.findInStock(c, productId));
    }

    /** Lô đã hết hạn hoặc sắp hết hạn trong {@code days} ngày. */
    public List<Batch> expiring(int days) throws SQLException {
        if (days < 0 || days > 3650) throw ApiException.badRequest("Số ngày không hợp lệ");
        return db.run(c -> batchDao.findExpiring(c, days));
    }

    /** Giá nhập mới chỉ áp dụng cho các lần bán sau: hóa đơn đã giữ giá nhập lúc bán. */
    public Batch updateBatch(int id, BatchRequest r) throws SQLException {
        BatchRequest clean = new BatchRequest(Validate.maxLength(Validate.trimToNull(r.code()), "Số lô", 50), r.expiresOn(),
                r.unitCost() == null ? null : Validate.nonNegative(r.unitCost(), "Giá nhập"));
        Batch after = db.tx(c -> {
            Batch old = batchDao.findById(c, id).orElseThrow(() -> ApiException.notFound("Không tìm thấy lô hàng #" + id));
            batchDao.update(c, id, clean);
            Batch b = batchDao.findById(c, id).orElseThrow();
            audit.record(c, "Sửa lô hàng", b.productName(), describe(old) + " → " + describe(b));
            return b;
        });
        live.publish(Topic.PRODUCTS);
        return after;
    }

    private static String describe(Batch b) {
        return "lô " + (b.code() == null ? "#" + b.id() : b.code()) + ", hạn " + (b.expiresOn() == null ? "không có" : DATE.format(b.expiresOn()))
                + ", giá nhập " + (b.unitCost() == null ? "không rõ" : Audit.vnd(b.unitCost()));
    }

    // ---------- Phiếu nhập ----------

    public List<Receipt> receipts() throws SQLException {
        return db.run(c -> receiptDao.findRecent(c, 200));
    }

    public Receipt receipt(int id) throws SQLException {
        return db.run(c -> receiptDao.findById(c, id).orElseThrow(() -> ApiException.notFound("Không tìm thấy phiếu nhập #" + id))
                .withItems(batchDao.findByReceipt(c, id)));
    }

    public Receipt createReceipt(ReceiptRequest r, int employeeId) throws SQLException {
        String requestId = Validate.maxLength(Validate.trimToNull(r.requestId()), "requestId", 64);
        if (requestId == null) return doCreateReceipt(r, employeeId);
        return recentReceipts.once(employeeId + ":" + requestId, () -> doCreateReceipt(r, employeeId));
    }

    private Receipt doCreateReceipt(ReceiptRequest r, int employeeId) throws SQLException {
        if (r.items() == null || r.items().isEmpty()) throw ApiException.badRequest("Phiếu nhập chưa có sản phẩm nào");
        if (r.items().size() > MAX_LINES) throw ApiException.badRequest("Mỗi phiếu tối đa " + MAX_LINES + " dòng");
        for (ReceiptRequest.Line l : r.items()) {
            Validate.required(Validate.required(l, "Sản phẩm").productId(), "Sản phẩm");
            Validate.positive(l.quantity(), "Số lượng");
            Validate.nonNegative(l.unitCost(), "Giá nhập");
            Validate.maxLength(l.batchCode(), "Số lô", 50);
            requireNotExpired(l.expiresOn());
        }
        String note = Validate.maxLength(Validate.trimToNull(r.note()), "Ghi chú", 255);
        int id = db.tx(c -> {
            if (r.supplierId() != null && supplierDao.findById(c, r.supplierId()).isEmpty()) {
                throw ApiException.badRequest("Nhà cung cấp #" + r.supplierId() + " không tồn tại");
            }
            int newId = receiptDao.insert(c, r.supplierId(), employeeId, note);
            String code = receiptDao.findById(c, newId).orElseThrow().code();
            // Luôn khóa sản phẩm theo id tăng dần, cùng thứ tự với lúc bán, để không deadlock
            for (var l : r.items().stream().sorted(Comparator.comparing(ReceiptRequest.Line::productId)).toList()) {
                stock.receive(c, l.productId(), newId, Validate.trimToNull(l.batchCode()), l.expiresOn(), l.unitCost(), l.quantity(), employeeId, "Phiếu nhập " + code);
            }
            audit.record(c, "Nhập hàng", code, describe(receiptDao.findById(c, newId).orElseThrow()));
            return newId;
        });
        live.publish(Topic.PRODUCTS);
        Receipt saved = receipt(id);
        log.info("Nhập kho {}: {} dòng", saved.code(), saved.itemCount());
        return saved;
    }

    /** Hủy phiếu nhập sai: chỉ được khi chưa bán hay xuất món nào của phiếu. */
    public Receipt cancelReceipt(int id, int employeeId) throws SQLException {
        Receipt r = receipt(id);
        db.tx(c -> {
            if (!receiptDao.cancel(c, id)) throw ApiException.conflict("Phiếu " + r.code() + " đã hủy trước đó");
            for (Batch b : r.items().stream().sorted(Comparator.comparing(Batch::productId)).toList()) {
                stock.cancelReceived(c, b, employeeId, "Hủy phiếu nhập " + r.code());
            }
            audit.record(c, "Hủy phiếu nhập", r.code(), describe(r));
            return null;
        });
        live.publish(Topic.PRODUCTS);
        return receipt(id);
    }

    private static String describe(Receipt r) {
        return (r.supplierName() == null ? "" : r.supplierName() + ", ") + r.itemCount() + " dòng, " + Audit.vnd(r.totalCost());
    }

    private static void requireNotExpired(LocalDate expiresOn) {
        if (expiresOn != null && expiresOn.isBefore(LocalDate.now())) throw ApiException.badRequest("Hạn sử dụng " + DATE.format(expiresOn) + " đã qua");
    }
}
