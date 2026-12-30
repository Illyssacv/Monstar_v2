package com.monstaring.service;

import com.monstaring.log.Log;
import com.monstaring.dao.CustomerDao;
import com.monstaring.dao.OnlineOrderDao;
import com.monstaring.dao.OrderDao;
import com.monstaring.dao.OrderDao.Discounts;
import com.monstaring.dao.ProductDao;
import com.monstaring.dao.ProductImageDao;
import com.monstaring.dao.ReviewDao;
import com.monstaring.db.Database;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.Role;
import com.monstaring.model.Customer;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.Order;
import com.monstaring.model.OrderItem;
import com.monstaring.model.Shipment;
import com.monstaring.model.ShippingPolicy;
import com.monstaring.model.Product;
import com.monstaring.model.ShopAccount;
import com.monstaring.model.ShopProduct;
import com.monstaring.model.Voucher;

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
import java.util.Set;
import java.util.stream.Stream;

/**
 * Web bán hàng cho khách (storefront/). Khách không cần tài khoản: ai có mã theo dõi
 * (ngẫu nhiên 192-bit, nằm trong link đơn hàng) thì xem và hủy được đơn đó.
 */
@Service
public class ShopService {

    private static final Log log = Log.of(ShopService.class);

    /** Số lượng tối đa mỗi sản phẩm trong một đơn; cũng là mức tồn kho cao nhất lộ ra ngoài. */
    private static final int MAX_QUANTITY = 20;
    /** API này công khai và đơn chờ có giữ hàng, nên giới hạn số đơn chờ của mỗi SĐT. */
    private static final int MAX_PENDING_PER_PHONE = 3;
    private static final int MAX_RELATED = 8;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Database db;
    private final LiveUpdates live;
    private final Duration pendingTimeout;
    private final ShippingPolicy shipping;
    private final OnlineOrderDao dao;
    private final OrderDao orderDao;
    private final ProductDao productDao;
    private final CustomerDao customerDao;
    private final OrderService orderService;
    private final VoucherService vouchers;
    private final InboxService inbox;
    private final ProductImageDao imageDao;
    private final ReviewDao reviewDao;

    /**
     * @param pendingHours đơn chờ xác nhận quá số giờ này thì tự hủy, 0 là không tự hủy
     * @param freeFrom     tiền hàng từ mức này được miễn phí giao, 0 là không miễn
     */
    public ShopService(Database db, LiveUpdates live, OnlineOrderDao dao, OrderDao orderDao, ProductDao productDao,
                       CustomerDao customerDao, OrderService orderService, VoucherService vouchers, InboxService inbox,
                       ProductImageDao imageDao, ReviewDao reviewDao,
                       @Value("${orders.pending-expire-hours}") long pendingHours,
                       @Value("${shop.shipping-fee}") BigDecimal shippingFee,
                       @Value("${shop.free-shipping-from}") BigDecimal freeFrom) {
        this.db = db;
        this.live = live;
        this.pendingTimeout = Duration.ofHours(pendingHours);
        this.shipping = new ShippingPolicy(shippingFee, freeFrom.signum() > 0 ? freeFrom : null);
        this.dao = dao;
        this.orderDao = orderDao;
        this.productDao = productDao;
        this.customerDao = customerDao;
        this.orderService = orderService;
        this.vouchers = vouchers;
        this.inbox = inbox;
        this.imageDao = imageDao;
        this.reviewDao = reviewDao;
    }

    public List<ShopProduct> products() throws SQLException {
        return db.run(c -> {
            Set<Integer> best = orderDao.findBestSellers(c);
            Map<Integer, List<Long>> uploaded = imageDao.findAllIds(c);
            Map<Integer, ReviewDao.Rating> ratings = reviewDao.findRatings(c);
            return productDao.search(c, null, null).stream()
                    .map(p -> new ShopProduct(p.id(), p.categoryId(), p.categoryName(), p.name(),
                            p.sellingPrice(), p.sellingPrice().compareTo(p.price()) < 0 ? p.price() : null,
                            Math.min(p.sellableQuantity(), MAX_QUANTITY), p.unit(), p.description(), images(p, uploaded), best.contains(p.id()),
                            ratings.containsKey(p.id()) ? ratings.get(p.id()).average() : null, ratings.containsKey(p.id()) ? ratings.get(p.id()).count() : 0))
                    .toList();
        });
    }

    private static List<String> images(Product p, Map<Integer, List<Long>> uploaded) {
        var ids = uploaded.getOrDefault(p.id(), List.of()).stream().map(ProductImageService::url);
        return Stream.concat(ids, Stream.ofNullable(p.imageUrl()).filter(url -> !url.isBlank())).toList();
    }

    /** Mã các sản phẩm hay được mua cùng, nhiều lần nhất lên đầu. */
    public List<Integer> related(int productId) throws SQLException {
        return db.run(c -> orderDao.findBoughtTogether(c, productId, MAX_RELATED));
    }

    public ShippingPolicy shipping() { return shipping; }

    /** Xem trước mã khuyến mãi. Lượt dùng của từng khách chỉ kiểm tra được khi đặt hàng, lúc đã có số điện thoại. */
    public Voucher voucher(String code) throws SQLException {
        return vouchers.check(code, null).forShop();
    }

    /**
     * Đặt hàng trong một transaction: trừ kho để giữ hàng, tạo đơn PENDING, lưu thông tin giao hàng.
     * Client tự sinh mã theo dõi và gửi lại đúng mã đó khi thử lại, nên đơn đã tạo rồi thì trả về đơn cũ.
     *
     * @param account khách đang đăng nhập, null nếu là khách vãng lai
     */
    public OnlineOrder placeOrder(ShopOrderRequest r, ShopAccount account) throws SQLException {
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
            BigDecimal goods = OrderService.totalOf(items);
            Integer customerId = customerDao.findOrCreateByPhone(c, new Customer(name, phone, null, address));
            Voucher voucher = vouchers.use(c, r.voucherCode(), customerId, goods);
            BigDecimal discount = voucher == null ? BigDecimal.ZERO : voucher.discountFor(goods);
            BigDecimal total = goods.subtract(discount).add(shipping.feeFor(goods));   // miễn phí giao xét trên giá trị hàng
            if (r.expectedTotal() != null && r.expectedTotal().compareTo(total) != 0) {
                throw ApiException.conflict("Giá sản phẩm, khuyến mãi hoặc phí giao hàng vừa thay đổi, vui lòng kiểm tra lại giỏ hàng");
            }
            String code = OrderService.newCode();
            int id = orderDao.insertOrder(c, code, customerId, employeeId, goods,
                    new Discounts(discount, voucher == null ? null : voucher.id(), discount, 0, BigDecimal.ZERO), BigDecimal.ONE, total, payment, "PENDING", note);
            orderDao.insertItems(c, id, items);
            orderService.recordSale(c, id, items, employeeId);
            dao.insert(c, id, token, name, phone, address, account == null ? null : account.id());
            dao.addHistory(c, id, "PENDING", null, employeeId);
            inbox.toRole(c, Role.CASHIER, "ORDER", "Đơn online mới " + code, Audit.vnd(total) + ", đang chờ xác nhận", "/online-orders");
            return null;
        });
        live.publish(Topic.ORDERS, Topic.PRODUCTS, Topic.INBOX);
        OnlineOrder placed = track(token);
        log.info("Đơn online {}: {}, {}", placed.code(), Audit.vnd(placed.finalAmount()), placed.status());
        return placed;
    }

    public OnlineOrder track(String token) throws SQLException {
        return db.run(c -> find(c, token));
    }

    /** Khách tự hủy, chỉ khi cửa hàng chưa xác nhận. */
    public OnlineOrder cancel(String token) throws SQLException {
        db.tx(c -> {
            Order o = orderDao.findById(c, find(c, token).orderId()).orElseThrow();
            if ("CANCELLED".equals(o.status())) return null;
            cancelPending(c, o, "Khách tự hủy trên web");
            inbox.toRole(c, Role.CASHIER, "ORDER", "Khách hủy đơn " + o.code(), Audit.vnd(o.finalAmount()) + ", hàng đã hoàn kho", "/online-orders");
            return null;
        });
        live.publish(Topic.ORDERS, Topic.PRODUCTS, Topic.INBOX);
        OnlineOrder o = track(token);
        log.info("Khách tự hủy đơn {}", o.code());
        return o;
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
                    cancelPending(c, orderDao.findById(c, id).orElseThrow(),
                            "Quá " + pendingTimeout.toHours() + " giờ chưa được xác nhận");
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

    /**
     * Khách và tác vụ nền chỉ được hủy đơn chưa xác nhận. Kiểm tra trên chính bản ghi sẽ đem đi cập nhật
     * có điều kiện, nên nhân viên xác nhận đúng lúc đó thì chỉ một bên thành công.
     */
    private void cancelPending(Connection c, Order o, String reason) throws SQLException {
        if (!"PENDING".equals(o.status())) {
            throw ApiException.conflict("Cửa hàng đã xác nhận đơn này, vui lòng gọi cửa hàng nếu muốn hủy");
        }
        orderService.changeStatus(c, o, "CANCELLED", reason, systemEmployeeId(c));
    }

    /** Danh sách cho nhân viên, không kèm mã theo dõi của khách. */
    public List<OnlineOrder> list(String status) throws SQLException {
        if (status != null) Validate.oneOf(status, "Trạng thái", "OPEN", "PENDING", "CONFIRMED", "SHIPPING", "PAID", "CANCELLED");
        return db.run(c -> dao.findRecent(c, status, 200)).stream()
                .map(o -> withExpiry(o).withoutToken()).toList();
    }

    /** Một đơn online kèm thông tin giao hàng, cho nhân viên. */
    public OnlineOrder get(int orderId) throws SQLException {
        return db.run(c -> withExpiry(dao.findByOrderId(c, orderId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn online #" + orderId)))
                .withDetails(orderDao.findItems(c, orderId), dao.findHistory(c, orderId), dao.findUpdates(c, orderId))
                .withoutToken());
    }

    /** Ghi người giao / hãng vận chuyển và mã vận đơn, sửa lại được cho tới khi đơn xong. */
    public OnlineOrder updateShipment(int orderId, Shipment s) throws SQLException {
        String url = Validate.maxLength(Validate.trimToNull(s.trackingUrl()), "Link vận đơn", 500);
        if (url != null && !url.matches("https?://\\S+")) {      // link hiện cho khách bấm nên chỉ nhận trang web
            throw ApiException.badRequest("Link vận đơn phải bắt đầu bằng https://");
        }
        Shipment clean = new Shipment(
                Validate.maxLength(Validate.required(s.carrier(), "Người giao"), "Người giao", 100),
                Validate.maxLength(Validate.trimToNull(s.phone()), "Số điện thoại người giao", 15),
                Validate.maxLength(Validate.trimToNull(s.trackingCode()), "Mã vận đơn", 50),
                url);
        return changeOpenOrder(orderId, c -> dao.updateShipment(c, orderId, clean));
    }

    /** Thêm một mốc tiến độ cho khách xem. */
    public OnlineOrder addUpdate(int orderId, String message, int employeeId) throws SQLException {
        String text = Validate.maxLength(Validate.required(message, "Nội dung"), "Nội dung", 200);
        return changeOpenOrder(orderId, c -> dao.addUpdate(c, orderId, text, employeeId));
    }

    private OnlineOrder changeOpenOrder(int orderId, Database.SqlWork<Boolean> change) throws SQLException {
        get(orderId);   // 404 nếu không có
        if (!db.run(change)) throw ApiException.conflict("Đơn đã xong hoặc đã hủy, không cập nhật giao hàng được nữa");
        live.publish(Topic.ORDERS);
        return get(orderId);
    }

    private OnlineOrder find(Connection c, String token) throws SQLException {
        OnlineOrder o = dao.findByToken(c, token).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn hàng"));
        int id = o.orderId();
        return withExpiry(o).forCustomer()
                .withDetails(orderDao.findItems(c, id), dao.findHistory(c, id), dao.findUpdates(c, id));
    }

    private OnlineOrder withExpiry(OnlineOrder o) {
        boolean expires = "PENDING".equals(o.status()) && !pendingTimeout.isZero();
        return expires ? o.withExpiresAt(o.createdAt().plus(pendingTimeout)) : o;
    }

    private int systemEmployeeId(Connection c) throws SQLException {
        return dao.findSystemEmployeeId(c).orElseThrow(() ->
                new IllegalStateException("Thiếu tài khoản hệ thống online-shop trong bảng employees"));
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
