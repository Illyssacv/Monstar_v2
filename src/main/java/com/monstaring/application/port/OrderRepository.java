package com.monstaring.application.port;

import com.monstaring.domain.model.Order;
import com.monstaring.domain.model.OrderItem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Cổng truy cập dữ liệu; hiện thực: infrastructure.persistence.JdbcOrderRepository. */
public interface OrderRepository {

    int insertOrder(String code, Integer customerId, int employeeId, BigDecimal total, BigDecimal discount, BigDecimal finalAmount, String paymentMethod, String note);
    void insertItems(int orderId, List<OrderItem> items);
    List<Order> search(LocalDate from, LocalDate to, String status, String keyword);
    Optional<Order> findById(int id);
    List<OrderItem> findItems(int orderId);
    boolean updateStatus(int id, String status);
    boolean softDelete(int id);
}
