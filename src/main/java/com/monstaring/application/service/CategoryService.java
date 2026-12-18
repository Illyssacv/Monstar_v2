package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;
import com.monstaring.application.port.*;
import com.monstaring.domain.model.Category;

import java.util.List;

/** UC-03 Product Attribute Management (danh mục). */
public class CategoryService {

    private final TransactionManager tx;
    private final CategoryRepository repo;

    public CategoryService(CategoryRepository repo, TransactionManager tx) {
        this.tx = tx;
        this.repo = repo;
    }

    public List<Category> list() {
        return repo.findAll();
    }

    public Category create(Category r) {
        String name = Validate.required(r.name(), "Tên danh mục");
        int id = repo.insert(name, r.description());
        return new Category(id, name, r.description());
    }

    public Category update(int id, Category r) {
        String name = Validate.required(r.name(), "Tên danh mục");
        if (!repo.update(id, name, r.description())) {
            throw BusinessException.notFound("Không tìm thấy danh mục #" + id);
        }
        return new Category(id, name, r.description());
    }

    public void delete(int id) {
        tx.inTransaction(() -> {
            if (repo.countActiveProducts(id) > 0) {
                throw BusinessException.conflict("Danh mục còn sản phẩm, hãy chuyển/xóa sản phẩm trước");
            }
            if (!repo.softDelete(id)) throw BusinessException.notFound("Không tìm thấy danh mục #" + id);
            return null;
        });
    }
}
