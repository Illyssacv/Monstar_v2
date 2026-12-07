package com.monstaring.service;

import com.monstaring.dao.CustomerDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.model.Customer;

import java.sql.SQLException;
import java.util.List;

/** UC-06 Customer Management. */
public class CustomerService {

    private final CustomerDao dao;

    public CustomerService(CustomerDao dao) { this.dao = dao; }

    public List<Customer> search(String keyword) throws SQLException {
        return Database.run(c -> dao.search(c, keyword));
    }

    public Customer get(int id) throws SQLException {
        return Database.run(c -> dao.findById(c, id))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy khách hàng #" + id));
    }

    public Customer create(Customer r) throws SQLException {
        Customer clean = clean(r);
        int id = Database.run(c -> dao.insert(c, clean));
        return get(id);
    }

    public Customer update(int id, Customer r) throws SQLException {
        Customer clean = clean(r);
        if (!Database.run(c -> dao.update(c, id, clean))) throw ApiException.notFound("Không tìm thấy khách hàng #" + id);
        return get(id);
    }

    public void delete(int id) throws SQLException {
        if (!Database.run(c -> dao.softDelete(c, id))) throw ApiException.notFound("Không tìm thấy khách hàng #" + id);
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
