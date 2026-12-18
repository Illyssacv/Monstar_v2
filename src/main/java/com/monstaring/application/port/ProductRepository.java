package com.monstaring.application.port;

import com.monstaring.application.dto.ProductRequest;
import com.monstaring.domain.model.Product;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Cổng truy cập dữ liệu; hiện thực: infrastructure.persistence.JdbcProductRepository. */
public interface ProductRepository {

    List<Product> search(String keyword, Integer categoryId);
    Optional<Product> findById(int id);
    Optional<Product> findByBarcode(String barcode);
    int insert(ProductRequest r);
    boolean update(int id, ProductRequest r);
    boolean softDelete(int id);
    BigDecimal changeStock(int productId, int delta);
    List<Product> findLowStock(int threshold);
}
