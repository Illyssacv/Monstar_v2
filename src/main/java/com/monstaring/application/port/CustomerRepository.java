package com.monstaring.application.port;

import com.monstaring.domain.model.Customer;
import java.util.List;
import java.util.Optional;

/** Cổng truy cập dữ liệu; hiện thực: infrastructure.persistence.JdbcCustomerRepository. */
public interface CustomerRepository {

    List<Customer> search(String keyword);
    Optional<Customer> findById(int id);
    int insert(Customer cu);
    boolean update(int id, Customer cu);
    boolean softDelete(int id);
    void addPoints(int id, int points);
}
