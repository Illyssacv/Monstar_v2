package com.monstaring.service;

import com.monstaring.dao.CategoryDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.db.Database;
import com.monstaring.dto.ProductRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Product;

import java.sql.SQLException;
import java.util.List;

/** UC-02 Product Management + UC-09 Product & Inventory Lookup. */
public class ProductService {

    private final ProductDao dao;
    private final CategoryDao categoryDao;

    public ProductService(ProductDao dao, CategoryDao categoryDao) {
        this.dao = dao;
        this.categoryDao = categoryDao;
    }

    public List<Product> search(String keyword, Integer categoryId) throws SQLException {
        return Database.run(c -> dao.search(c, keyword, categoryId));
    }

    public Product get(int id) throws SQLException {
        return Database.run(c -> dao.findById(c, id))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm #" + id));
    }

    public Product getByBarcode(String barcode) throws SQLException {
        return Database.run(c -> dao.findByBarcode(c, barcode))
                .orElseThrow(() -> ApiException.notFound("Không có sản phẩm mã " + barcode));
    }

    public List<Product> lowStock(int threshold) throws SQLException {
        return Database.run(c -> dao.findLowStock(c, threshold));
    }

    public Product create(ProductRequest r) throws SQLException {
        validate(r);
        if (r.stockQuantity() != null && r.stockQuantity() < 0) throw ApiException.badRequest("Tồn kho không được âm");
        int id = Database.run(c -> dao.insert(c, r));
        return get(id);
    }

    public Product update(int id, ProductRequest r) throws SQLException {
        validate(r);
        Validate.required(r.version(), "version");
        boolean ok = Database.run(c -> dao.update(c, id, r));
        if (!ok) {
            get(id); // ném 404 nếu không tồn tại
            throw ApiException.conflict("Sản phẩm vừa được người khác cập nhật, hãy tải lại rồi sửa");
        }
        return get(id);
    }

    public void delete(int id) throws SQLException {
        if (!Database.run(c -> dao.softDelete(c, id))) throw ApiException.notFound("Không tìm thấy sản phẩm #" + id);
    }

    private void validate(ProductRequest r) throws SQLException {
        Validate.required(r.name(), "Tên sản phẩm");
        Validate.nonNegative(r.price(), "Giá bán");
        Integer catId = Validate.required(r.categoryId(), "Danh mục");
        if (Database.run(c -> categoryDao.findById(c, catId)).isEmpty()) {
            throw ApiException.badRequest("Danh mục #" + catId + " không tồn tại");
        }
    }
}
