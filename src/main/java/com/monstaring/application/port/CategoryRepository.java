package com.monstaring.application.port;

import com.monstaring.domain.model.Category;
import java.util.List;
import java.util.Optional;

/** Cổng truy cập dữ liệu; hiện thực: infrastructure.persistence.JdbcCategoryRepository. */
public interface CategoryRepository {

    List<Category> findAll();
    Optional<Category> findById(int id);
    int insert(String name, String description);
    boolean update(int id, String name, String description);
    boolean softDelete(int id);
    int countActiveProducts(int categoryId);
}
