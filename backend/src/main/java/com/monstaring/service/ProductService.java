package com.monstaring.service;

import com.monstaring.dao.CategoryDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.db.Database;
import com.monstaring.dto.ProductRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.Product;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** UC-02 Product Management + UC-09 Product & Inventory Lookup. */
@Service
public class ProductService {

    private final Database db;
    private final LiveUpdates live;
    private final ProductDao dao;
    private final CategoryDao categoryDao;
    private final Stock stock;
    private final Audit audit;

    public ProductService(Database db, LiveUpdates live, ProductDao dao, CategoryDao categoryDao, Stock stock, Audit audit) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.categoryDao = categoryDao;
        this.stock = stock;
        this.audit = audit;
    }

    public List<Product> search(String keyword, Integer categoryId) throws SQLException {
        return db.run(c -> dao.search(c, keyword, categoryId));
    }

    public Product get(int id) throws SQLException {
        return db.run(c -> dao.findById(c, id))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm #" + id));
    }

    public Product getByBarcode(String barcode) throws SQLException {
        return db.run(c -> dao.findByBarcode(c, barcode))
                .orElseThrow(() -> ApiException.notFound("Không có sản phẩm mã " + barcode));
    }

    public List<Product> lowStock() throws SQLException {
        return db.run(dao::findLowStock);
    }

    public Product create(ProductRequest r, int employeeId) throws SQLException {
        validate(r);
        if (r.stockQuantity() != null && r.stockQuantity() < 0) throw ApiException.badRequest("Tồn kho không được âm");
        int id = db.tx(c -> {
            int newId = dao.insert(c, r);
            if (r.stockQuantity() != null && r.stockQuantity() > 0) {
                stock.receive(c, newId, null, null, null, null, r.stockQuantity(), employeeId, "Tồn kho ban đầu");
            }
            audit.record(c, "Thêm sản phẩm", r.name(), "giá " + Audit.vnd(r.price()) + ", tồn đầu "
                    + (r.stockQuantity() == null ? 0 : r.stockQuantity()));
            return newId;
        });
        live.publish(Topic.PRODUCTS);
        return get(id);
    }

    public Product update(int id, ProductRequest r) throws SQLException {
        validate(r);
        Validate.required(r.version(), "version");
        Product old = get(id); // ném 404 nếu không tồn tại
        db.tx(c -> {
            // version khớp nghĩa là chưa ai sửa từ lúc đọc, nên "old" đúng là giá trị ngay trước lần sửa này
            if (!old.version().equals(r.version()) || !dao.update(c, id, r)) {
                throw ApiException.conflict("Sản phẩm vừa được người khác cập nhật, hãy tải lại rồi sửa");
            }
            String changes = describeChanges(old, dao.findById(c, id).orElseThrow());
            if (!changes.isEmpty()) audit.record(c, "Sửa sản phẩm", old.name(), changes);
            return null;
        });
        live.publish(Topic.PRODUCTS);
        return get(id);
    }

    public void delete(int id) throws SQLException {
        Product p = get(id);
        db.tx(c -> {
            dao.softDelete(c, id);
            audit.record(c, "Xóa sản phẩm", p.name(), "giá " + Audit.vnd(p.price()) + ", còn tồn " + p.stockQuantity());
            return null;
        });
        live.publish(Topic.PRODUCTS);
    }

    private static String describeChanges(Product a, Product b) {
        List<String> changes = new ArrayList<>();
        if (a.price().compareTo(b.price()) != 0) changes.add("giá " + Audit.vnd(a.price()) + " → " + Audit.vnd(b.price()));
        addChange(changes, "giá giảm", describeSale(a), describeSale(b));
        addChange(changes, "tên", a.name(), b.name());
        addChange(changes, "danh mục", a.categoryName(), b.categoryName());
        addChange(changes, "barcode", a.barcode(), b.barcode());
        addChange(changes, "đơn vị", a.unit(), b.unit());
        if (!a.lowStockAt().equals(b.lowStockAt())) changes.add("báo sắp hết từ " + a.lowStockAt() + " → " + b.lowStockAt());
        if (!Objects.equals(a.description(), b.description())) changes.add("mô tả");
        if (!Objects.equals(a.imageUrl(), b.imageUrl())) changes.add("ảnh");
        return String.join(", ", changes);
    }

    private static String describeSale(Product p) {
        if (p.salePrice() == null) return null;
        return Audit.vnd(p.salePrice()) + (p.saleEndsOn() == null ? "" : " tới " + p.saleEndsOn().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
    }

    private static void addChange(List<String> changes, String field, String from, String to) {
        if (!Objects.equals(from, to)) changes.add(field + " " + Objects.toString(from, "(trống)") + " → " + Objects.toString(to, "(trống)"));
    }

    private void validate(ProductRequest r) throws SQLException {
        Validate.required(r.name(), "Tên sản phẩm");
        Validate.nonNegative(r.price(), "Giá bán");
        if (r.salePrice() != null && (r.salePrice().signum() <= 0 || r.salePrice().compareTo(r.price()) >= 0)) {
            throw ApiException.badRequest("Giá giảm phải lớn hơn 0 và thấp hơn giá bán");
        }
        if (r.salePrice() == null && r.saleEndsOn() != null) throw ApiException.badRequest("Chưa nhập giá giảm");
        if (r.lowStockAt() != null && r.lowStockAt() < 0) throw ApiException.badRequest("Mức báo sắp hết không được âm");
        Integer catId = Validate.required(r.categoryId(), "Danh mục");
        if (db.run(c -> categoryDao.findById(c, catId)).isEmpty()) {
            throw ApiException.badRequest("Danh mục #" + catId + " không tồn tại");
        }
    }
}
