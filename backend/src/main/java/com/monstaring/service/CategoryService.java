package com.monstaring.service;

import com.monstaring.dao.CategoryDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.model.Category;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.List;

/** UC-03 Product Attribute Management (danh mục). */
@Service
public class CategoryService {

    private final Database db;
    private final CategoryDao dao;

    public CategoryService(Database db, CategoryDao dao) {
        this.db = db;
        this.dao = dao;
    }

    public List<Category> list() throws SQLException {
        return db.run(dao::findAll);
    }

    public Category create(Category r) throws SQLException {
        String name = Validate.required(r.name(), "Tên danh mục");
        int id = db.run(c -> dao.insert(c, name, r.description()));
        return new Category(id, name, r.description());
    }

    public Category update(int id, Category r) throws SQLException {
        String name = Validate.required(r.name(), "Tên danh mục");
        if (!db.run(c -> dao.update(c, id, name, r.description()))) {
            throw ApiException.notFound("Không tìm thấy danh mục #" + id);
        }
        return new Category(id, name, r.description());
    }

    public void delete(int id) throws SQLException {
        db.tx(c -> {
            if (dao.countActiveProducts(c, id) > 0) {
                throw ApiException.conflict("Danh mục còn sản phẩm, hãy chuyển/xóa sản phẩm trước");
            }
            if (!dao.softDelete(c, id)) throw ApiException.notFound("Không tìm thấy danh mục #" + id);
            return null;
        });
    }
}
