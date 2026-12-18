package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;
import com.monstaring.application.port.*;
import com.monstaring.application.dto.CheckoutRequest;
import com.monstaring.domain.model.Order;
import com.monstaring.domain.model.OrderItem;

import java.math.BigDecimal;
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

    private final TransactionManager tx;
    /** 10.000đ = 1 điểm tích lũy. */
    private static final BigDecimal VND_PER_POINT = BigDecimal.valueOf(10_000);
    private static final DateTimeFormatter CODE_FMT = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    private final OrderRepository orderRepo;
    private final ProductRepository productRepo;
    private final CustomerRepository customerRepo;
    private final InventoryRepository inventoryRepo;

    public OrderService(OrderRepository orderRepo, ProductRepository productRepo, CustomerRepository customerRepo, InventoryRepository inventoryRepo, TransactionManager tx) {
        this.tx = tx;
        this.orderRepo = orderRepo;
        this.productRepo = productRepo;
        this.customerRepo = customerRepo;
        this.inventoryRepo = inventoryRepo;
    }

    /**
     * Thanh toán – TẤT CẢ trong một transaction:
     *  1. Trừ tồn kho từng sản phẩm (UPDATE có điều kiện, không đủ hàng -> rollback toàn bộ)
     *  2. INSERT orders, INSERT order_details
     *  3. Ghi inventory_transactions (SALE), cộng điểm khách hàng
     */
    public Order checkout(CheckoutRequest req, int employeeId) {
        if (req.items() == null || req.items().isEmpty()) throw BusinessException.badRequest("Giỏ hàng đang trống");
        String payment = req.paymentMethod() == null ? "CASH"
                : Validate.oneOf(req.paymentMethod(), "Phương thức thanh toán", "CASH", "QR", "CARD");
        BigDecimal discount = req.discount() == null ? BigDecimal.ZERO : Validate.nonNegative(req.discount(), "Giảm giá");

        // Gộp các dòng trùng sản phẩm (bảng order_details có UNIQUE(order_id, product_id))
        Map<Integer, Integer> lines = new LinkedHashMap<>();
        for (CheckoutRequest.Line l : req.items()) {
            int pid = Validate.required(l.productId(), "Mã sản phẩm");
            lines.merge(pid, Validate.positive(l.quantity(), "Số lượng"), Integer::sum);
        }

        int orderId = tx.inTransaction(() -> {
            if (req.customerId() != null && customerRepo.findById(req.customerId()).isEmpty()) {
                throw BusinessException.badRequest("Khách hàng #" + req.customerId() + " không tồn tại");
            }

            List<OrderItem> items = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (var e : lines.entrySet()) {
                int pid = e.getKey(), qty = e.getValue();
                BigDecimal price = productRepo.changeStock(pid, -qty);
                if (price == null) {
                    String name = productRepo.findById(pid).map(p -> p.name() + " (còn " + p.stockQuantity() + ")")
                            .orElse("#" + pid);
                    throw BusinessException.conflict("Không đủ tồn kho: " + name);
                }
                BigDecimal subtotal = price.multiply(BigDecimal.valueOf(qty));
                items.add(new OrderItem(pid, null, qty, price, subtotal));
                total = total.add(subtotal);
            }

            if (discount.compareTo(total) > 0) throw BusinessException.badRequest("Giảm giá lớn hơn tổng tiền");
            BigDecimal finalAmount = total.subtract(discount);

            int id = orderRepo.insertOrder(newCode(), req.customerId(), employeeId, total, discount,
                    finalAmount, payment, Validate.trimToNull(req.note()));
            orderRepo.insertItems(id, items);
            for (OrderItem it : items) {
                inventoryRepo.insert(it.productId(), employeeId, "SALE", -it.quantity(), "Hóa đơn #" + id);
            }
            if (req.customerId() != null) {
                customerRepo.addPoints(req.customerId(), finalAmount.divideToIntegralValue(VND_PER_POINT).intValue());
            }
            return id;
        });
        return get(orderId);
    }

    public List<Order> search(LocalDate from, LocalDate to, String status, String keyword) {
        return orderRepo.search(from, to, status, keyword);
    }

    public Order get(int id) {
        return orderRepo.findById(id)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy hóa đơn #" + id));
    }

    /** Đổi trạng thái. Hủy hóa đơn đã thanh toán sẽ hoàn lại tồn kho và trừ điểm. */
    public Order changeStatus(int id, String newStatus, int employeeId) {
        Validate.oneOf(newStatus, "Trạng thái", "PENDING", "PAID", "CANCELLED");
        tx.inTransaction(() -> {
            Order o = orderRepo.findById(id).orElseThrow(() -> BusinessException.notFound("Không tìm thấy hóa đơn #" + id));
            if ("CANCELLED".equals(o.status())) throw BusinessException.conflict("Hóa đơn đã hủy, không thể đổi trạng thái");

            if ("CANCELLED".equals(newStatus) && "PAID".equals(o.status())) {
                for (OrderItem it : o.items()) {
                    productRepo.changeStock(it.productId(), it.quantity());
                    inventoryRepo.insert(it.productId(), employeeId, "ADJUST", it.quantity(), "Hủy hóa đơn " + o.code());
                }
                if (o.customerId() != null) {
                    customerRepo.addPoints(o.customerId(), -o.finalAmount().divideToIntegralValue(VND_PER_POINT).intValue());
                }
            }
            orderRepo.updateStatus(id, newStatus);
            return null;
        });
        return get(id);
    }

    public void delete(int id) {
        if (!orderRepo.softDelete(id)) throw BusinessException.notFound("Không tìm thấy hóa đơn #" + id);
    }

    private static String newCode() {
        return "HD" + LocalDateTime.now().format(CODE_FMT) + ThreadLocalRandom.current().nextInt(100, 1000);
    }
}
