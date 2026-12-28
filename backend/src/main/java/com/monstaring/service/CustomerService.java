package com.monstaring.service;

import com.monstaring.dao.CustomerDao;
import com.monstaring.dao.OrderDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.loyalty.Loyalty;
import com.monstaring.model.Customer;
import com.monstaring.model.CustomerHistory;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.List;

/** UC-06 Customer Management. */
@Service
public class CustomerService {

    private final Database db;
    private static final int HISTORY_LIMIT = 100;

    private final CustomerDao dao;
    private final OrderDao orderDao;
    private final Loyalty loyalty;

    public CustomerService(Database db, CustomerDao dao, OrderDao orderDao, Loyalty loyalty) {
        this.db = db;
        this.dao = dao;
        this.orderDao = orderDao;
        this.loyalty = loyalty;
    }

    public List<Customer> search(String keyword) throws SQLException {
        return db.run(c -> dao.search(c, keyword)).stream().map(this::withTier).toList();
    }

    public Customer get(int id) throws SQLException {
        return db.run(c -> dao.findById(c, id)).map(this::withTier)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy khách hàng #" + id));
    }

    /** Các hóa đơn và thay đổi điểm gần nhất. */
    public CustomerHistory history(int id) throws SQLException {
        get(id);
        return db.run(c -> new CustomerHistory(orderDao.findByCustomer(c, id, HISTORY_LIMIT), dao.findPoints(c, id, HISTORY_LIMIT)));
    }

    private Customer withTier(Customer cu) { return cu.withTier(loyalty.policy().tierFor(cu.totalSpent()).name()); }

    public Customer create(Customer r) throws SQLException {
        Customer clean = clean(r);
        int id = db.run(c -> dao.insert(c, clean));
        return get(id);
    }

    public Customer update(int id, Customer r) throws SQLException {
        Customer clean = clean(r);
        if (!db.run(c -> dao.update(c, id, clean))) throw ApiException.notFound("Không tìm thấy khách hàng #" + id);
        return get(id);
    }

    public void delete(int id) throws SQLException {
        if (!db.run(c -> dao.softDelete(c, id))) throw ApiException.notFound("Không tìm thấy khách hàng #" + id);
    }

    private Customer clean(Customer r) {
        return new Customer(
                Validate.required(r.fullName(), "Họ tên"),
                Validate.phone(r.phone(), true),
                Validate.trimToNull(r.email()),
                Validate.trimToNull(r.address()));
    }
}
