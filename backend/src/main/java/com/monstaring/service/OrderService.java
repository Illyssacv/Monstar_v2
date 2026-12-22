package com.monstaring.service;

import com.monstaring.dao.CustomerDao;
import com.monstaring.dao.InventoryDao;
import com.monstaring.dao.OrderDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.db.Database;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.Order;
import com.monstaring.model.OrderItem;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ThreadLocalRandom;

/** UC-05 Point of Sale + UC-07 Invoice Management. */
@Service
public class OrderService {

    /** 10.000đ = 1 điểm tích lũy. */
    private static final BigDecimal VND_PER_POINT = BigDecimal.valueOf(10_000);
    private static final DateTimeFormatter CODE_FMT = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    private final Database db;
    private final LiveUpdates live;
    private final RecentRequests<Order> recentCheckouts = new RecentRequests<>(Duration.ofMinutes(15));
    private final OrderDao orderDao;
    private final ProductDao productDao;
    private final CustomerDao customerDao;
    private final InventoryDao inventoryDao;

    public OrderService(Database db, LiveUpdates live, OrderDao orderDao, ProductDao productDao, CustomerDao customerDao, InventoryDao inventoryDao) {
        this.db = db;
        this.live = live;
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
     * Client gửi lại cùng {@code requestId} thì nhận lại hóa đơn cũ, không bán hai lần.
     */
    public Order checkout(CheckoutRequest req, int employeeId) throws SQLException {
        String requestId = Validate.maxLength(Validate.trimToNull(req.requestId()), "requestId", 64);
        if (requestId == null) return createOrder(req, employeeId);
        return recentCheckouts.once(employeeId + ":" + requestId, () -> createOrder(req, employeeId));
    }

    private Order createOrder(CheckoutRequest req, int employeeId) throws SQLException {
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

        int orderId = db.tx(c -> {
            if (req.customerId() != null && customerDao.findById(c, req.customerId()).isEmpty()) {
                throw ApiException.badRequest("Khách hàng #" + req.customerId() + " không tồn tại");
            }

            List<OrderItem> items = takeStock(c, lines);
            BigDecimal total = totalOf(items);
            if (discount.compareTo(total) > 0) throw ApiException.badRequest("Giảm giá lớn hơn tổng tiền");
            BigDecimal finalAmount = total.subtract(discount);

            int id = orderDao.insertOrder(c, newCode(), req.customerId(), employeeId, total, discount,
                    finalAmount, payment, "PAID", Validate.trimToNull(req.note()));
            orderDao.insertItems(c, id, items);
            recordSale(c, id, items, employeeId);
            if (req.customerId() != null) {
                customerDao.addPoints(c, req.customerId(), pointsOf(finalAmount));
            }
            return id;
        });
        live.publish(Topic.ORDERS, Topic.PRODUCTS);
        return get(orderId);
    }

    public List<Order> search(LocalDate from, LocalDate to, String status, String keyword) throws SQLException {
        return db.run(c -> orderDao.search(c, from, to, status, keyword));
    }

    public Order get(int id) throws SQLException {
        return db.run(c -> orderDao.findById(c, id))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy hóa đơn #" + id));
    }

    /**
     * Đổi trạng thái. PENDING là đơn online đang giữ hàng, chờ xử lý:
     *  - PENDING → PAID: đã giao và thu tiền, cộng điểm
     *  - PENDING / PAID → CANCELLED: hoàn kho (đơn PAID thì trừ lại điểm)
     */
    public Order changeStatus(int id, String newStatus, int employeeId) throws SQLException {
        Validate.oneOf(newStatus, "Trạng thái", "PENDING", "PAID", "CANCELLED");
        db.tx(c -> {
            Order o = orderDao.findById(c, id).orElseThrow(() -> ApiException.notFound("Không tìm thấy hóa đơn #" + id));
            changeStatus(c, o, newStatus, employeeId);
            return null;
        });
        live.publish(Topic.ORDERS, Topic.PRODUCTS);
        return get(id);
    }

    void changeStatus(Connection c, Order o, String newStatus, int employeeId) throws SQLException {
        if (o.status().equals(newStatus)) return;
        if ("CANCELLED".equals(o.status())) throw ApiException.conflict("Hóa đơn đã hủy, không thể đổi trạng thái");
        if ("PENDING".equals(newStatus)) throw ApiException.conflict("Hóa đơn đã thanh toán, chỉ có thể hủy");
        if (!orderDao.updateStatus(c, o.id(), o.status(), newStatus)) {
            throw ApiException.conflict("Hóa đơn vừa được người khác cập nhật, hãy tải lại");
        }

        if ("CANCELLED".equals(newStatus)) {
            for (OrderItem it : sortedByProduct(o.items())) {
                productDao.restock(c, it.productId(), it.quantity());
                inventoryDao.insert(c, it.productId(), employeeId, "ADJUST", it.quantity(), "Hủy hóa đơn " + o.code());
            }
        }
        if (o.customerId() != null) {
            if ("PAID".equals(newStatus)) customerDao.addPoints(c, o.customerId(), pointsOf(o.finalAmount()));
            else if ("PAID".equals(o.status())) customerDao.addPoints(c, o.customerId(), -pointsOf(o.finalAmount()));
        }
    }

    public void delete(int id) throws SQLException {
        if ("PENDING".equals(get(id).status())) {   // ẩn đơn đang giữ hàng thì số hàng đó sẽ kẹt lại
            throw ApiException.conflict("Đơn đang chờ xử lý, hãy hoàn tất hoặc hủy trước khi xóa");
        }
        if (!db.run(c -> orderDao.softDelete(c, id))) throw ApiException.notFound("Không tìm thấy hóa đơn #" + id);
        live.publish(Topic.ORDERS);
    }

    // ---------- Dùng chung cho POS và đơn online (ShopService) ----------

    /** Trừ kho mọi dòng và trả về chi tiết theo giá hiện tại; thiếu hàng thì ném 409 để rollback. */
    List<OrderItem> takeStock(Connection c, Map<Integer, Integer> lines) throws SQLException {
        // Luôn khóa sản phẩm theo id tăng dần để hai đơn cùng lúc không deadlock
        Map<Integer, BigDecimal> prices = new HashMap<>();
        for (int pid : new TreeSet<>(lines.keySet())) {
            BigDecimal price = productDao.changeStock(c, pid, -lines.get(pid));
            if (price == null) {
                String name = productDao.findById(c, pid).map(p -> p.name() + " (còn " + p.stockQuantity() + ")")
                        .orElse("#" + pid);
                throw ApiException.conflict("Không đủ tồn kho: " + name);
            }
            prices.put(pid, price);
        }
        List<OrderItem> items = new ArrayList<>();
        lines.forEach((pid, qty) -> {
            BigDecimal price = prices.get(pid);
            items.add(new OrderItem(pid, null, qty, price, price.multiply(BigDecimal.valueOf(qty))));
        });
        return items;
    }

    void recordSale(Connection c, int orderId, List<OrderItem> items, int employeeId) throws SQLException {
        for (OrderItem it : items) {
            inventoryDao.insert(c, it.productId(), employeeId, "SALE", -it.quantity(), "Hóa đơn #" + orderId);
        }
    }

    static BigDecimal totalOf(List<OrderItem> items) {
        return items.stream().map(OrderItem::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<OrderItem> sortedByProduct(List<OrderItem> items) {
        return items.stream().sorted(Comparator.comparing(OrderItem::productId)).toList();
    }

    private static int pointsOf(BigDecimal amount) {
        return amount.divideToIntegralValue(VND_PER_POINT).intValue();
    }

    static String newCode() {
        return "HD" + LocalDateTime.now().format(CODE_FMT) + ThreadLocalRandom.current().nextInt(100, 1000);
    }
}
