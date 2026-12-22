package com.monstaring.service;

import com.monstaring.dao.CustomerDao;
import com.monstaring.dao.OnlineOrderDao;
import com.monstaring.dao.OrderDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.db.Database;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.Customer;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.OrderItem;
import com.monstaring.model.ShopProduct;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Web bán hàng cho khách (storefront/). Khách không cần tài khoản: ai có mã theo dõi
 * (ngẫu nhiên 192-bit, nằm trong link đơn hàng) thì xem và hủy được đơn đó.
 */
@Service
public class ShopService {

    /** Số lượng tối đa mỗi sản phẩm trong một đơn; cũng là mức tồn kho cao nhất lộ ra ngoài. */
    private static final int MAX_QUANTITY = 20;
    /** API này công khai và đơn chờ có giữ hàng, nên giới hạn số đơn chờ của mỗi SĐT. */
    private static final int MAX_PENDING_PER_PHONE = 3;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Database db;
    private final LiveUpdates live;
    private final Duration pendingTimeout;
    private final OnlineOrderDao dao;
    private final OrderDao orderDao;
    private final ProductDao productDao;
    private final CustomerDao customerDao;
    private final OrderService orderService;

    /** @param pendingHours đơn chờ quá số giờ này thì tự hủy, 0 là không tự hủy */
    public ShopService(Database db, LiveUpdates live, OnlineOrderDao dao, OrderDao orderDao, ProductDao productDao,
                       CustomerDao customerDao, OrderService orderService,
                       @Value("${orders.pending-expire-hours}") long pendingHours) {
        this.db = db;
        this.live = live;
        this.pendingTimeout = Duration.ofHours(pendingHours);
        this.dao = dao;
        this.orderDao = orderDao;
        this.productDao = productDao;
        this.customerDao = customerDao;
        this.orderService = orderService;
    }

    public List<ShopProduct> products() throws SQLException {
        return db.run(c -> productDao.search(c, null, null)).stream()
                .map(p -> new ShopProduct(p.id(), p.categoryId(), p.categoryName(), p.name(), p.price(),
                        Math.min(p.stockQuantity(), MAX_QUANTITY), p.unit(), p.description(), p.imageUrl()))
                .toList();
    }

    /**
     * Đặt hàng trong một transaction: trừ kho để giữ hàng, tạo đơn PENDING, lưu thông tin giao hàng.
     * Client tự sinh mã theo dõi và gửi lại đúng mã đó khi thử lại, nên đơn đã tạo rồi thì trả về đơn cũ.
     */
    public OnlineOrder placeOrder(ShopOrderRequest r) throws SQLException {
        String name = Validate.maxLength(Validate.required(r.recipientName(), "Họ tên"), "Họ tên", 100);
        String phone = Validate.phone(r.phone(), true);
        String address = Validate.maxLength(Validate.required(r.address(), "Địa chỉ"), "Địa chỉ", 255);
        String note = Validate.maxLength(Validate.trimToNull(r.note()), "Ghi chú", 255);
        String payment = Validate.oneOf(r.paymentMethod(), "Phương thức thanh toán", "CASH", "QR");
        Map<Integer, Integer> lines = mergeLines(r.items());

        String token = r.trackingToken() == null ? newToken() : validToken(r.trackingToken());
        db.tx(c -> {
            dao.lockPhone(c, phone);
            if (dao.findByToken(c, token).isPresent()) return null;
            if (dao.countPendingByPhone(c, phone) >= MAX_PENDING_PER_PHONE) {
                throw ApiException.conflict("Số điện thoại này đang có " + MAX_PENDING_PER_PHONE
                        + " đơn chờ xác nhận, vui lòng đợi cửa hàng xử lý");
            }
            int employeeId = systemEmployeeId(c);
            List<OrderItem> items = orderService.takeStock(c, lines);
            BigDecimal total = OrderService.totalOf(items);
            if (r.expectedTotal() != null && r.expectedTotal().compareTo(total) != 0) {
                throw ApiException.conflict("Giá sản phẩm vừa thay đổi, vui lòng kiểm tra lại giỏ hàng");
            }
            Integer customerId = customerDao.findOrCreateByPhone(c, new Customer(null, name, phone, null, address, 0));
            int id = orderDao.insertOrder(c, OrderService.newCode(), customerId, employeeId, total, BigDecimal.ZERO,
                    total, payment, "PENDING", note);
            orderDao.insertItems(c, id, items);
            orderService.recordSale(c, id, items, employeeId);
            dao.insert(c, id, token, name, phone, address);
            return null;
        });
        live.publish(Topic.ORDERS, Topic.PRODUCTS);
        return track(token);
    }

    public OnlineOrder track(String token) throws SQLException {
        return db.run(c -> find(c, token));
    }

    /** Khách tự hủy, chỉ khi cửa hàng chưa xử lý. */
    public OnlineOrder cancel(String token) throws SQLException {
        db.tx(c -> {
            OnlineOrder o = find(c, token);
            if ("PAID".equals(o.status())) throw ApiException.conflict("Đơn đã hoàn tất, vui lòng liên hệ cửa hàng");
            orderService.changeStatus(c, orderDao.findById(c, o.orderId()).orElseThrow(), "CANCELLED", systemEmployeeId(c));
            return null;
        });
        live.publish(Topic.ORDERS, Topic.PRODUCTS);
        return track(token);
    }

    /**
     * Hủy các đơn chờ quá hạn. Mỗi đơn một transaction để một đơn lỗi không giữ chân các đơn khác.
     *
     * @return số đơn đã hủy
     */
    public int cancelExpired() throws SQLException {
        if (pendingTimeout.isZero()) return 0;
        int cancelled = 0;
        for (int id : db.run(c -> dao.findPendingIdsBefore(c, OffsetDateTime.now().minus(pendingTimeout)))) {
            try {
                db.tx(c -> {
                    var order = orderDao.findById(c, id).orElseThrow();
                    orderService.changeStatus(c, order, "CANCELLED", systemEmployeeId(c));
                    return null;
                });
                cancelled++;
            } catch (ApiException e) {
                // nhân viên hoặc khách vừa xử lý đơn này trước
            }
        }
        if (cancelled > 0) live.publish(Topic.ORDERS, Topic.PRODUCTS);
        return cancelled;
    }

    /** Danh sách cho nhân viên, không kèm mã theo dõi của khách. */
    public List<OnlineOrder> list(String status) throws SQLException {
        if (status != null) Validate.oneOf(status, "Trạng thái", "PENDING", "PAID", "CANCELLED");
        return db.run(c -> dao.findRecent(c, status, 200)).stream()
                .map(o -> withExpiry(o).withoutToken()).toList();
    }

    /** Một đơn online kèm thông tin giao hàng, cho nhân viên. */
    public OnlineOrder get(int orderId) throws SQLException {
        return db.run(c -> withExpiry(dao.findByOrderId(c, orderId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn online #" + orderId)))
                .withItems(orderDao.findItems(c, orderId))
                .withoutToken());
    }

    private OnlineOrder find(Connection c, String token) throws SQLException {
        OnlineOrder o = dao.findByToken(c, token).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn hàng"));
        return withExpiry(o).withItems(orderDao.findItems(c, o.orderId()));
    }

    private OnlineOrder withExpiry(OnlineOrder o) {
        boolean expires = "PENDING".equals(o.status()) && !pendingTimeout.isZero();
        return expires ? o.withExpiresAt(o.createdAt().plus(pendingTimeout)) : o;
    }

    private int systemEmployeeId(Connection c) throws SQLException {
        return dao.findSystemEmployeeId(c).orElseThrow(() ->
                new IllegalStateException("Thiếu tài khoản online-shop, hãy chạy database/03_online_shop.sql"));
    }

    private static Map<Integer, Integer> mergeLines(List<CheckoutRequest.Line> items) {
        if (items == null || items.isEmpty()) throw ApiException.badRequest("Giỏ hàng đang trống");
        Map<Integer, Integer> lines = new LinkedHashMap<>();
        for (CheckoutRequest.Line l : items) {
            Validate.required(l, "Sản phẩm");
            int pid = Validate.required(l.productId(), "Mã sản phẩm");
            // Chặn từng dòng trước khi cộng dồn để tổng không tràn số
            int qty = Math.min(Validate.positive(l.quantity(), "Số lượng"), MAX_QUANTITY + 1);
            if (lines.merge(pid, qty, Integer::sum) > MAX_QUANTITY) {
                throw ApiException.badRequest("Mỗi sản phẩm đặt tối đa " + MAX_QUANTITY);
            }
        }
        return lines;
    }

    private static String validToken(String token) {
        if (!token.matches("[A-Za-z0-9_-]{32}")) throw ApiException.badRequest("Mã theo dõi không hợp lệ");
        return token;
    }

    private static String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
