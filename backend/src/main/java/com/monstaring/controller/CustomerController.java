package com.monstaring.controller;

import com.monstaring.loyalty.Loyalty;
import com.monstaring.model.Customer;
import com.monstaring.model.CustomerHistory;
import com.monstaring.model.LoyaltyPolicy;
import com.monstaring.service.CustomerService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;

/** UC-06 Customer Management – CASHIER trở lên. */
@RestController
@RequestMapping("/api/customers")
@PreAuthorize("hasRole('CASHIER')")
public class CustomerController {

    private final CustomerService service;
    private final Loyalty loyalty;

    public CustomerController(CustomerService service, Loyalty loyalty) {
        this.service = service;
        this.loyalty = loyalty;
    }

    @GetMapping
    public List<Customer> search(@RequestParam(required = false) String q) throws SQLException {
        return service.search(q);
    }

    @GetMapping("/{id}")
    public Customer get(@PathVariable int id) throws SQLException {
        return service.get(id);
    }

    /** Hóa đơn và lịch sử điểm của khách, mỗi loại tối đa 100 dòng mới nhất. */
    @GetMapping("/{id}/history")
    public CustomerHistory history(@PathVariable int id) throws SQLException {
        return service.history(id);
    }

    /** Luật tích điểm, đổi điểm và các hạng thành viên. */
    @GetMapping("/loyalty")
    public LoyaltyPolicy loyalty() {
        return loyalty.policy();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Customer create(@RequestBody Customer body) throws SQLException {
        return service.create(body);
    }

    @PutMapping("/{id}")
    public Customer update(@PathVariable int id, @RequestBody Customer body) throws SQLException {
        return service.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable int id) throws SQLException {
        service.delete(id);
    }
}
