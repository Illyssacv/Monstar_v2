package com.monstaring.service;

import com.monstaring.dao.CustomerDao;
import com.monstaring.dao.InventoryDao;
import com.monstaring.dao.OrderDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.db.Database;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Order;
import com.monstaring.model.OrderItem;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** UC-05 Point of Sale + UC-07 Invoice Management. */
public class OrderService {

    /** 10.000đ = 1 điểm tích lũy. */
    private static final BigDecimal VND_PER_POINT = BigDecimal.valueOf(10_000);
    private static final DateTimeFormatter CODE_FMT = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    private final OrderDao orderDao;
    private final ProductDao productDao;
    private final CustomerDao customerDao;
    private final InventoryDao inventoryDao;

    public OrderService(OrderDao orderDao, ProductDao productDao, CustomerDao customerDao, InventoryDao inventoryDao) {
        this.orderDao = orderDao;
        this.productDao = productDao;
        this.customerDao = customerDao;
        this.inventoryDao = inventoryDao;
    }

    /**
     * Thanh toán – TẤT CẢ trong một transaction:
     *  1. Trừ tồn kho từng sản phẩm (UPDATE có điều kiện, không đủ hàng -> rollback toàn bộ)
     *  2. INSERT orders, INSERT order_details
     *  3. Ghi inventory_transactions (SALE), cộng điểm khách hàng
     */
    public Order checkout(CheckoutRequest req, int employeeId) throws SQLException {
        if (req.items() == null || req.items().isEmpty()) throw ApiException.badRequest("Giỏ hàng đang trống");
        String payment = req.paymentMethod() == null ? "CASH"
                : Validate.oneOf(req.paymentMethod(), "Phương thức thanh toán", "CASH", "QR", "CARD");
        BigDecimal discount = req.discount() == null ? BigDecimal.ZERO : Validate.nonNegative(req.discount(), "Giảm giá");

        // Gộp các dòng trùng sản phẩm (bảng order_details có UNIQUE(order_id, product_id))
        Map<Integer, Integer> lines = new LinkedHashMap<>();
        for (CheckoutRequest.Line l : req.items()) {
            int pid = Validate.required(l.productId(), "Mã sản phẩm");
            lines.merge(pid, Validate.positive(l.quantity(), "Số lượng"), Integer::sum);
        }

        int orderId = Database.tx(c -> {
            if (req.customerId() != null && customerDao.findById(c, req.customerId()).isEmpty()) {
                throw ApiException.badRequest("Khách hàng #" + req.customerId() + " không tồn tại");
            }

            List<OrderItem> items = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (var e : lines.entrySet()) {
                int pid = e.getKey(), qty = e.getValue();
                BigDecimal price = productDao.changeStock(c, pid, -qty);
                if (price == null) {
                    String name = productDao.findById(c, pid).map(p -> p.name() + " (còn " + p.stockQuantity() + ")")
                            .orElse("#" + pid);
                    throw ApiException.conflict("Không đủ tồn kho: " + name);
                }
                BigDecimal subtotal = price.multiply(BigDecimal.valueOf(qty));
                items.add(new OrderItem(pid, null, qty, price, subtotal));
                total = total.add(subtotal);
            }

            if (discount.compareTo(total) > 0) throw ApiException.badRequest("Giảm giá lớn hơn tổng tiền");
            BigDecimal finalAmount = total.subtract(discount);

            int id = orderDao.insertOrder(c, newCode(), req.customerId(), employeeId, total, discount,
                    finalAmount, payment, Validate.trimToNull(req.note()));
            orderDao.insertItems(c, id, items);
            for (OrderItem it : items) {
                inventoryDao.insert(c, it.productId(), employeeId, "SALE", -it.quantity(), "Hóa đơn #" + id);
            }
            if (req.customerId() != null) {
                customerDao.addPoints(c, req.customerId(), finalAmount.divideToIntegralValue(VND_PER_POINT).intValue());
            }
            return id;
        });
        return get(orderId);
    }

    public List<Order> search(LocalDate from, LocalDate to, String status, String keyword) throws SQLException {
        return Database.run(c -> orderDao.search(c, from, to, status, keyword));
    }

    public Order get(int id) throws SQLException {
        return Database.run(c -> orderDao.findById(c, id))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy hóa đơn #" + id));
    }

    /** Đổi trạng thái. Hủy hóa đơn đã thanh toán sẽ hoàn lại tồn kho và trừ điểm. */
    public Order changeStatus(int id, String newStatus, int employeeId) throws SQLException {
        Validate.oneOf(newStatus, "Trạng thái", "PENDING", "PAID", "CANCELLED");
        Database.tx(c -> {
            Order o = orderDao.findById(c, id).orElseThrow(() -> ApiException.notFound("Không tìm thấy hóa đơn #" + id));
            if ("CANCELLED".equals(o.status())) throw ApiException.conflict("Hóa đơn đã hủy, không thể đổi trạng thái");

            if ("CANCELLED".equals(newStatus) && "PAID".equals(o.status())) {
                for (OrderItem it : o.items()) {
                    productDao.changeStock(c, it.productId(), it.quantity());
                    inventoryDao.insert(c, it.productId(), employeeId, "ADJUST", it.quantity(), "Hủy hóa đơn " + o.code());
                }
                if (o.customerId() != null) {
                    customerDao.addPoints(c, o.customerId(), -o.finalAmount().divideToIntegralValue(VND_PER_POINT).intValue());
                }
            }
            orderDao.updateStatus(c, id, newStatus);
            return null;
        });
        return get(id);
    }

    public void delete(int id) throws SQLException {
        if (!Database.run(c -> orderDao.softDelete(c, id))) throw ApiException.notFound("Không tìm thấy hóa đơn #" + id);
    }

    private static String newCode() {
        return "HD" + LocalDateTime.now().format(CODE_FMT) + ThreadLocalRandom.current().nextInt(100, 1000);
    }
}
