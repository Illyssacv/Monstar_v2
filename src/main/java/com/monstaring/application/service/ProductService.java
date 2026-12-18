package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;
import com.monstaring.application.port.*;
import com.monstaring.application.dto.ProductRequest;
import com.monstaring.domain.model.Product;

import java.util.List;

/** UC-02 Product Management + UC-09 Product & Inventory Lookup. */
public class ProductService {

    private final ProductRepository repo;
    private final CategoryRepository categoryRepo;

    public ProductService(ProductRepository repo, CategoryRepository categoryRepo) {
        this.repo = repo;
        this.categoryRepo = categoryRepo;
    }

    public List<Product> search(String keyword, Integer categoryId) {
        return repo.search(keyword, categoryId);
    }

    public Product get(int id) {
        return repo.findById(id)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy sản phẩm #" + id));
    }

    public Product getByBarcode(String barcode) {
        return repo.findByBarcode(barcode)
                .orElseThrow(() -> BusinessException.notFound("Không có sản phẩm mã " + barcode));
    }

    public List<Product> lowStock(int threshold) {
        return repo.findLowStock(threshold);
    }

    public Product create(ProductRequest r) {
        validate(r);
        if (r.stockQuantity() != null && r.stockQuantity() < 0) throw BusinessException.badRequest("Tồn kho không được âm");
        int id = repo.insert(r);
        return get(id);
    }

    public Product update(int id, ProductRequest r) {
        validate(r);
        Validate.required(r.version(), "version");
        boolean ok = repo.update(id, r);
        if (!ok) {
            get(id); // ném 404 nếu không tồn tại
            throw BusinessException.conflict("Sản phẩm vừa được người khác cập nhật, hãy tải lại rồi sửa");
        }
        return get(id);
    }

    public void delete(int id) {
        if (!repo.softDelete(id)) throw BusinessException.notFound("Không tìm thấy sản phẩm #" + id);
    }

    private void validate(ProductRequest r) {
        Validate.required(r.name(), "Tên sản phẩm");
        Validate.nonNegative(r.price(), "Giá bán");
        Integer catId = Validate.required(r.categoryId(), "Danh mục");
        if (categoryRepo.findById(catId).isEmpty()) {
            throw BusinessException.badRequest("Danh mục #" + catId + " không tồn tại");
        }
    }
}
