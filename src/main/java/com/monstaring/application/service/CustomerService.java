package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;
import com.monstaring.application.port.*;
import com.monstaring.domain.model.Customer;

import java.util.List;

/** UC-06 Customer Management. */
public class CustomerService {

    private final CustomerRepository repo;

    public CustomerService(CustomerRepository repo) { this.repo = repo; }

    public List<Customer> search(String keyword) {
        return repo.search(keyword);
    }

    public Customer get(int id) {
        return repo.findById(id)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy khách hàng #" + id));
    }

    public Customer create(Customer r) {
        Customer clean = clean(r);
        int id = repo.insert(clean);
        return get(id);
    }

    public Customer update(int id, Customer r) {
        Customer clean = clean(r);
        if (!repo.update(id, clean)) throw BusinessException.notFound("Không tìm thấy khách hàng #" + id);
        return get(id);
    }

    public void delete(int id) {
        if (!repo.softDelete(id)) throw BusinessException.notFound("Không tìm thấy khách hàng #" + id);
    }

    private Customer clean(Customer r) {
        return new Customer(null,
                Validate.required(r.fullName(), "Họ tên"),
                Validate.phone(r.phone(), true),
                Validate.trimToNull(r.email()),
                Validate.trimToNull(r.address()),
                0);
    }
}
