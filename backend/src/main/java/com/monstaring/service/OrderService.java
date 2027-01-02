package com.monstaring.service;

import com.monstaring.log.Log;
import com.monstaring.dao.AppointmentDao;
import com.monstaring.dao.CashDao;
import com.monstaring.dao.CustomerDao;
import com.monstaring.dao.OnlineOrderDao;
import com.monstaring.dao.OrderDao;
import com.monstaring.dao.OrderDao.Discounts;
import com.monstaring.dao.PackingDao;
import com.monstaring.dao.PetServiceDao;
import com.monstaring.dao.ReturnDao;
import com.monstaring.db.Database;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.ReturnRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.loyalty.Loyalty;
import com.monstaring.model.Appointment;
import com.monstaring.model.Department;
import com.monstaring.model.LoyaltyPolicy;
import com.monstaring.model.Order;
import com.monstaring.model.OrderItem;
import com.monstaring.model.OrderStatus;
import com.monstaring.model.PaymentQr;
import com.monstaring.model.PetService;
import com.monstaring.model.ServiceLine;
import com.monstaring.model.Voucher;
import com.monstaring.payment.VietQr;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** UC-05 Point of Sale + UC-07 Invoice Management. */
@Service
public class OrderService {

    private static final Log log = Log.of(OrderService.class);

    private static final DateTimeFormatter CODE_FMT = DateTimeFormatter.ofPattern("yyMMddHHmmss");
    private static final Pattern CODE_PATTERN = Pattern.compile("HD\\d{15}");
    private static final AtomicInteger CODE_SEQUENCE = new AtomicInteger(ThreadLocalRandom.current().nextInt(1000));

    private final Database db;
    private final LiveUpdates live;
    private final RecentRequests<Order> recentCheckouts = new RecentRequests<>(Duration.ofMinutes(15));
    private final RecentRequests<Order> recentReturns = new RecentRequests<>(Duration.ofMinutes(15));
    private final OrderDao orderDao;
    private final CustomerDao customerDao;
    private final Stock stock;
    private final OnlineOrderDao onlineOrderDao;
    private final ReturnDao returnDao;
    private final CashDao cashDao;
    private final VoucherService vouchers;
    private final LoyaltyPolicy loyalty;
    private final VietQr vietQr;
    private final Audit audit;
    private final InboxService inbox;
    private final PackingDao packingDao;
    private final AppointmentDao appointmentDao;
    private final PetServiceDao petServiceDao;

    public OrderService(Database db, LiveUpdates live, OrderDao orderDao, CustomerDao customerDao, Stock stock,
                        OnlineOrderDao onlineOrderDao, ReturnDao returnDao, CashDao cashDao, VoucherService vouchers, Loyalty loyalty,
                        VietQr vietQr, Audit audit, InboxService inbox, PackingDao packingDao,
                        AppointmentDao appointmentDao, PetServiceDao petServiceDao) {
        this.db = db;
        this.live = live;
        this.orderDao = orderDao;
        this.customerDao = customerDao;
        this.stock = stock;
        this.onlineOrderDao = onlineOrderDao;
        this.returnDao = returnDao;
        this.cashDao = cashDao;
        this.vouchers = vouchers;
        this.loyalty = loyalty.policy();
        this.vietQr = vietQr;
        this.audit = audit;
        this.inbox = inbox;
        this.packingDao = packingDao;
        this.appointmentDao = appointmentDao;
        this.petServiceDao = petServiceDao;
    }

    /**
     * Thanh toán – TẤT CẢ trong một transaction:
     *  1. Trừ tồn kho từng sản phẩm (UPDATE có điều kiện, không đủ hàng -> rollback toàn bộ)
     *  2. INSERT orders, INSERT order_details
     *     Dịch vụ thú cưng nằm ở order_services: lịch hẹn đã làm xong, hoặc bán thẳng
     *  3. Ghi inventory_transactions (SALE), trừ điểm đã đổi, cộng điểm mới, ghi tiền mặt vào ca thu ngân
     * Mã khuyến mãi và điểm được kiểm tra lại ở đây, số tiền giảm luôn do backend tính.
     * Client gửi lại cùng {@code requestId} thì nhận lại hóa đơn cũ, không bán hai lần.
     */
    public Order checkout(CheckoutRequest req, int employeeId) throws SQLException {
        String requestId = Validate.maxLength(Validate.trimToNull(req.requestId()), "requestId", 64);
        if (requestId == null) return createOrder(req, employeeId);
        return recentCheckouts.once(employeeId + ":" + requestId, () -> createOrder(req, employeeId));
    }

    private Order createOrder(CheckoutRequest req, int employeeId) throws SQLException {
        List<CheckoutRequest.Line> goods = req.items() == null ? List.of() : req.items();
        List<Long> appointments = req.appointmentIds() == null ? List.of() : req.appointmentIds();
        List<CheckoutRequest.ServiceItem> services = req.services() == null ? List.of() : req.services();
        if (goods.isEmpty() && appointments.isEmpty() && services.isEmpty()) throw ApiException.badRequest("Giỏ hàng đang trống");
        String payment = req.paymentMethod() == null ? "CASH"
                : Validate.oneOf(req.paymentMethod(), "Phương thức thanh toán", "CASH", "QR", "CARD");
        BigDecimal manual = req.discount() == null ? BigDecimal.ZERO : Validate.nonNegative(req.discount(), "Giảm giá");

        int pointsUsed = req.pointsUsed() == null ? 0 : req.pointsUsed();
        if (pointsUsed < 0) throw ApiException.badRequest("Số điểm không được âm");
        if (pointsUsed > 0) {
            if (req.customerId() == null) throw ApiException.badRequest("Chọn khách hàng trước khi đổi điểm");
            if (loyalty.pointValue().signum() == 0) throw ApiException.badRequest("Cửa hàng chưa bật đổi điểm");
            if (pointsUsed % loyalty.redeemStep() != 0) throw ApiException.badRequest("Số điểm đổi phải là bội số của " + loyalty.redeemStep());
        }

        String code = req.code() == null ? newCode() : req.code();
        if (!CODE_PATTERN.matcher(code).matches()) throw ApiException.badRequest("Mã hóa đơn không hợp lệ");
        Map<Integer, Integer> lines = mergeLines(goods);

        int orderId = db.tx(c -> {
            if (req.customerId() != null && customerDao.findById(c, req.customerId()).isEmpty()) {
                throw ApiException.badRequest("Khách hàng #" + req.customerId() + " không tồn tại");
            }

            List<OrderItem> items = takeStock(c, lines);
            List<ServiceLine> serviceLines = serviceLines(c, appointments, services);
            BigDecimal total = serviceLines.stream().map(ServiceLine::subtotal).reduce(totalOf(items), BigDecimal::add);
            Voucher voucher = vouchers.use(c, req.voucherCode(), req.customerId(), total);
            BigDecimal voucherDiscount = voucher == null ? BigDecimal.ZERO : voucher.discountFor(total);
            BigDecimal pointsDiscount = loyalty.discountFor(pointsUsed);
            BigDecimal discount = manual.add(voucherDiscount).add(pointsDiscount);
            if (discount.compareTo(total) > 0) throw ApiException.badRequest("Giảm giá lớn hơn tổng tiền");
            BigDecimal finalAmount = total.subtract(discount);
            if (req.expectedTotal() != null && req.expectedTotal().compareTo(finalAmount) != 0) {
                throw ApiException.conflict("Giá hoặc khuyến mãi vừa đổi: hóa đơn giờ là " + Audit.vnd(finalAmount) + ", không phải "
                        + Audit.vnd(req.expectedTotal()) + ". Khách đã chuyển tiền thì chỉnh ô giảm giá cho khớp rồi thanh toán lại");
            }

            if (pointsUsed > 0) {
                int balance = customerDao.lockPoints(c, req.customerId());
                if (balance < pointsUsed) throw ApiException.conflict("Khách chỉ còn " + balance + " điểm");
            }
            BigDecimal rate = req.customerId() == null ? BigDecimal.ONE : rateBefore(c, req.customerId(), 0);
            Discounts discounts = new Discounts(discount, voucher == null ? null : voucher.id(), voucherDiscount, pointsUsed, pointsDiscount);
            int id = orderDao.insertOrder(c, code, req.customerId(), employeeId, total, discounts, rate,
                    finalAmount, payment, "PAID", Validate.trimToNull(req.note()));
            orderDao.insertItems(c, id, items);
            recordSale(c, id, items, employeeId);
            appointmentDao.insertOrderServices(c, id, serviceLines);
            for (long appointment : new TreeSet<>(appointments)) appointmentDao.charge(c, appointment, id);
            if (req.customerId() != null) {
                customerDao.addPoints(c, req.customerId(), id, -pointsUsed, "Đổi điểm lấy giảm giá");
                customerDao.addPoints(c, req.customerId(), id, loyalty.pointsFor(finalAmount, rate), "Mua hàng");
            }
            if ("CASH".equals(payment)) addCash(c, employeeId, id, finalAmount);
            return id;
        });
        live.publish(Topic.ORDERS, Topic.PRODUCTS, Topic.SERVICES);
        Order sold = get(orderId);
        log.info("Bán hóa đơn {}: {}, {}", sold.code(), Audit.vnd(sold.finalAmount()), sold.paymentMethod());
        return sold;
    }

    public List<Order> search(LocalDate from, LocalDate to, String status, String keyword) throws SQLException {
        return db.run(c -> orderDao.search(c, from, to, status, keyword));
    }

    public Order get(int id) throws SQLException {
        return db.run(c -> orderDao.findById(c, id))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy hóa đơn #" + id));
    }

    /**
     * Đổi trạng thái theo thứ tự trong {@link OrderStatus}. Đơn online giữ hàng từ lúc đặt tới khi hoàn tất:
     *  - → PAID: đã giao và thu tiền, cộng điểm
     *  - → CANCELLED: hoàn kho (đơn đã PAID thì hoàn tiền và trừ lại điểm), trừ phần khách đã trả trước đó
     */
    public Order changeStatus(int id, String newStatus, String reason, int employeeId) throws SQLException {
        parseStatus(newStatus);
        String note = Validate.maxLength(Validate.trimToNull(reason), "Lý do", 200);
        db.tx(c -> {
            Order o = orderDao.findById(c, id).orElseThrow(() -> ApiException.notFound("Không tìm thấy hóa đơn #" + id));
            changeStatus(c, o, newStatus, note, employeeId);
            if ("CANCELLED".equals(newStatus) && !"CANCELLED".equals(o.status())) audit.record(c, "Hủy hóa đơn", o.code(), describe(o, note));
            return null;
        });
        live.publish(Topic.ORDERS, Topic.PRODUCTS, Topic.INBOX, Topic.SERVICES);
        Order after = get(id);
        log.info("Đơn {} chuyển sang: {}", after.code(), OrderStatus.labelOf(after.status()));
        return after;
    }

    void changeStatus(Connection c, Order o, String newStatus, String reason, int employeeId) throws SQLException {
        if (o.status().equals(newStatus)) return;
        OrderStatus from = parseStatus(o.status()), to = parseStatus(newStatus);
        if (from == OrderStatus.CANCELLED) throw ApiException.conflict("Hóa đơn đã hủy, không thể đổi trạng thái");
        if (!from.canBecome(to)) {
            throw ApiException.conflict("Đơn đang ở bước \"" + from.label() + "\", không quay lại \"" + to.label() + "\" được");
        }
        if (!orderDao.updateStatus(c, o.id(), o.status(), newStatus)) {
            throw ApiException.conflict("Hóa đơn vừa được người khác cập nhật, hãy tải lại");
        }
        // Đọc lại sau khi đã khóa hóa đơn: khách có thể vừa trả vài món
        if (from == OrderStatus.PAID) o = orderDao.findById(c, o.id()).orElseThrow();
        log.debug("Đơn {}: {} → {}", o.code(), from.label(), to.label());
        if (o.online()) onlineOrderDao.addHistory(c, o.id(), newStatus, reason, employeeId);

        if (to == OrderStatus.CANCELLED) {
            String note = "Hủy hóa đơn " + o.code() + (reason == null ? "" : ": " + reason);
            for (OrderItem it : sortedByProduct(o.items())) {
                stock.giveBack(c, o.id(), it.productId(), it.quantity() - it.returnedQuantity(), employeeId, note);
            }
            appointmentDao.uncharge(c, o.id());
        }
        if (o.online() && to == OrderStatus.CONFIRMED) {
            inbox.toDepartments(c, List.of(Department.PACKING), employeeId, "PACKING", "Đóng gói đơn " + o.code(), packingList(o), "/packing");
        } else if (o.online() && to == OrderStatus.CANCELLED) {
            tellCancelled(c, o, from, employeeId);
        }
        if (to == OrderStatus.PAID || from == OrderStatus.PAID) {
            BigDecimal amount = o.finalAmount().subtract(o.refundedAmount());
            if (paidIntoDrawer(c, o)) addCash(c, employeeId, o.id(), to == OrderStatus.PAID ? amount : amount.negate());
        }
        if (o.customerId() != null) {
            if (to == OrderStatus.PAID) {
                BigDecimal rate = rateBefore(c, o.customerId(), o.id());
                orderDao.setPointRate(c, o.id(), rate);
                customerDao.addPoints(c, o.customerId(), o.id(), loyalty.pointsFor(goodsPaid(o), rate), "Mua hàng");
            } else if (to == OrderStatus.CANCELLED) {
                // Trả điểm đã đổi trước, để khoản thu lại điểm tích được ngay sau đó có đủ mà trừ
                customerDao.addPoints(c, o.customerId(), o.id(), o.pointsStillUsed(), "Hủy hóa đơn, trả lại điểm đã đổi");
                if (from == OrderStatus.PAID) {
                    customerDao.addPoints(c, o.customerId(), o.id(), -loyalty.pointsFor(goodsPaid(o), o.pointRate()), "Hủy hóa đơn, thu lại điểm đã tích");
                }
            }
        }
    }

    /**
     * Khách trả lại một phần hóa đơn đã thanh toán – trong một transaction: hoàn kho, hoàn tiền,
     * thu lại điểm đã tích và trả lại điểm đã đổi theo phần hàng trả.
     * Hóa đơn và các món còn lại giữ nguyên. Phí giao hàng không hoàn.
     */
    public Order returnItems(int id, ReturnRequest req, int employeeId) throws SQLException {
        String requestId = Validate.maxLength(Validate.trimToNull(req.requestId()), "requestId", 64);
        if (requestId == null) return doReturn(id, req, employeeId);
        return recentReturns.once(employeeId + ":" + requestId, () -> doReturn(id, req, employeeId));
    }

    private Order doReturn(int id, ReturnRequest req, int employeeId) throws SQLException {
        if (req.items() == null || req.items().isEmpty()) throw ApiException.badRequest("Chưa chọn món nào để trả");
        String method = Validate.oneOf(req.refundMethod(), "Cách hoàn tiền", "CASH", "TRANSFER");
        String reason = Validate.maxLength(Validate.trimToNull(req.reason()), "Lý do", 200);
        Map<Integer, Integer> lines = mergeLines(req.items());

        db.tx(c -> {
            orderDao.lock(c, id);
            Order o = orderDao.findById(c, id).orElseThrow(() -> ApiException.notFound("Không tìm thấy hóa đơn #" + id));
            if (!"PAID".equals(o.status())) throw ApiException.conflict("Chỉ trả hàng được với hóa đơn đã thanh toán");

            Map<Integer, OrderItem> bought = new HashMap<>();
            for (OrderItem it : o.items()) bought.put(it.productId(), it);
            for (var line : lines.entrySet()) {
                OrderItem it = bought.get(line.getKey());
                if (it == null) throw ApiException.badRequest("Hóa đơn không có sản phẩm #" + line.getKey());
                int left = it.quantity() - it.returnedQuantity();
                if (line.getValue() > left) {
                    throw ApiException.conflict(left == 0 ? it.productName() + " đã trả hết" : it.productName() + " chỉ còn " + left + " món chưa trả");
                }
            }
            BigDecimal refund = o.refundFor(lines);
            returnDao.insert(c, id, employeeId, refund, method, reason, lines);

            String note = "Trả hàng " + o.code() + (reason == null ? "" : ": " + reason);
            for (int pid : new TreeSet<>(lines.keySet())) stock.giveBack(c, id, pid, lines.get(pid), employeeId, note);
            if (o.customerId() != null) {
                BigDecimal before = goodsPaid(o);
                int earned = loyalty.pointsFor(before, o.pointRate()), left = loyalty.pointsFor(before.subtract(refund), o.pointRate());
                customerDao.addPoints(c, o.customerId(), id, o.pointsBackFor(lines), "Trả hàng, trả lại điểm đã đổi");
                customerDao.addPoints(c, o.customerId(), id, left - earned, "Trả hàng, thu lại điểm đã tích");
            }
            if ("CASH".equals(method)) addCash(c, employeeId, id, refund.negate());
            int count = lines.values().stream().mapToInt(Integer::intValue).sum();
            audit.record(c, "Trả hàng", o.code(), "%d món, hoàn %s %s%s".formatted(count, Audit.vnd(refund),
                    "CASH".equals(method) ? "tiền mặt" : "chuyển khoản", reason == null ? "" : " – " + reason));
            return null;
        });
        live.publish(Topic.ORDERS, Topic.PRODUCTS);
        Order after = get(id);
        log.info("Trả hàng {}: đã hoàn tổng cộng {}", after.code(), Audit.vnd(after.refundedAmount()));
        return after;
    }

    // ---------- Mã VietQR ----------

    /** Cấp trước mã hóa đơn cho lần bán sắp tới: khách quét, thu ngân thấy tiền về rồi mới thanh toán với mã này. */
    public PaymentQr newPaymentQr(BigDecimal amount) {
        return vietQr.create(newCode(), Validate.nonNegative(Validate.required(amount, "Số tiền"), "Số tiền"));
    }

    /** Mã cho đơn online khách chọn chuyển khoản khi nhận hàng. */
    public PaymentQr paymentQr(int id) throws SQLException {
        Order o = get(id);
        if (!OrderStatus.isOpen(o.status())) throw ApiException.conflict("Hóa đơn này không còn chờ thanh toán");
        return vietQr.create(o.code(), o.finalAmount());
    }

    /** Báo những bộ phận đang giữ hàng: chưa gói thì đóng gói, gói rồi thì cả hai, đang giao thì giao hàng. */
    private void tellCancelled(Connection c, Order o, OrderStatus from, int employeeId) throws SQLException {
        if (from != OrderStatus.CONFIRMED && from != OrderStatus.SHIPPING) return;
        boolean shipping = from == OrderStatus.SHIPPING, packed = !shipping && packingDao.isPacked(c, o.id());
        List<Department> holders = shipping ? List.of(Department.DELIVERY) : packed ? List.of(Department.PACKING, Department.DELIVERY) : List.of(Department.PACKING);
        inbox.toDepartments(c, holders, employeeId, "PACKING", "Đơn " + o.code() + (shipping || packed ? " đã hủy, không giao nữa" : " đã hủy, ngừng đóng gói"),
                packingList(o), "/packing");
    }

    /** Chỉ có món và số lượng: người đóng gói không cần quyền xem thông tin khách. */
    static String packingList(Order o) {
        return o.items().stream().map(it -> it.quantity() + " × " + it.productName()).collect(Collectors.joining("\n"));
    }

    private static String describe(Order o, String reason) {
        return Audit.vnd(o.finalAmount()) + ", trước đó: " + OrderStatus.labelOf(o.status()).toLowerCase()
                + (reason == null ? "" : " – " + reason);
    }

    private static OrderStatus parseStatus(String status) {
        return OrderStatus.valueOf(Validate.oneOf(status, "Trạng thái",
                Arrays.stream(OrderStatus.values()).map(Enum::name).toArray(String[]::new)));
    }

    public void delete(int id) throws SQLException {
        Order o = get(id);
        if (OrderStatus.isOpen(o.status())) {   // ẩn đơn đang giữ hàng thì số hàng đó sẽ kẹt lại
            throw ApiException.conflict("Đơn online chưa xong, hãy hoàn tất hoặc hủy trước khi xóa");
        }
        db.tx(c -> {
            if (!orderDao.softDelete(c, id)) throw ApiException.notFound("Không tìm thấy hóa đơn #" + id);
            audit.record(c, "Xóa hóa đơn", o.code(), describe(o, null));
            return null;
        });
        live.publish(Topic.ORDERS);
    }

    // ---------- Dùng chung cho POS và đơn online (ShopService) ----------

    /** Trừ kho mọi dòng và trả về chi tiết theo giá hiện tại; thiếu hàng thì ném 409 để rollback. */
    List<OrderItem> takeStock(Connection c, Map<Integer, Integer> lines) throws SQLException {
        // Luôn khóa sản phẩm theo id tăng dần để hai đơn cùng lúc không deadlock
        Map<Integer, BigDecimal> prices = new HashMap<>();
        for (int pid : new TreeSet<>(lines.keySet())) {
            prices.put(pid, stock.reserve(c, pid, lines.get(pid)));
        }
        List<OrderItem> items = new ArrayList<>();
        lines.forEach((pid, qty) -> {
            BigDecimal price = prices.get(pid);
            items.add(new OrderItem(pid, null, qty, price, price.multiply(BigDecimal.valueOf(qty)), 0));
        });
        return items;
    }

    /** Dịch vụ của hóa đơn. Lịch hẹn giữ giá đã báo khách và bị khóa để hai quầy không cùng tính tiền; bán thẳng thì theo bảng giá hiện tại. */
    private List<ServiceLine> serviceLines(Connection c, List<Long> appointmentIds, List<CheckoutRequest.ServiceItem> direct) throws SQLException {
        List<ServiceLine> lines = new ArrayList<>();
        for (Long id : new TreeSet<>(appointmentIds)) {
            Appointment a = appointmentDao.lock(c, id).orElseThrow(() -> ApiException.badRequest("Lịch hẹn #" + id + " không tồn tại"));
            if (a.orderCode() != null) throw ApiException.conflict("Dịch vụ của " + a.petName() + " đã tính tiền ở hóa đơn " + a.orderCode());
            if (!"DONE".equals(a.status())) throw ApiException.conflict("Dịch vụ của " + a.petName() + " chưa làm xong");
            lines.addAll(a.services());
        }
        for (CheckoutRequest.ServiceItem item : direct) {
            int id = Validate.required(item.serviceId(), "Dịch vụ"), quantity = Validate.positive(item.quantity(), "Số lượng");
            PetService s = petServiceDao.findById(c, id).orElseThrow(() -> ApiException.badRequest("Dịch vụ #" + id + " không còn nữa"));
            String size = Validate.oneOf(item.size(), "Cỡ", "SMALL", "MEDIUM", "LARGE");
            BigDecimal price = switch (size) {
                case "SMALL" -> s.priceSmall();
                case "MEDIUM" -> s.priceMedium();
                default -> s.priceLarge();
            };
            lines.add(new ServiceLine(id, null, s.name(), null, quantity, price, price.multiply(BigDecimal.valueOf(quantity))));
        }
        return lines;
    }

    void recordSale(Connection c, int orderId, List<OrderItem> items, int employeeId) throws SQLException {
        for (OrderItem it : items) stock.recordSale(c, orderId, it, employeeId);
    }

    /** Gộp các dòng trùng sản phẩm (bảng order_details có UNIQUE(order_id, product_id)). */
    private static Map<Integer, Integer> mergeLines(List<CheckoutRequest.Line> items) {
        Map<Integer, Integer> lines = new LinkedHashMap<>();
        for (CheckoutRequest.Line l : items) {
            int pid = Validate.required(l.productId(), "Mã sản phẩm");
            lines.merge(pid, Validate.positive(l.quantity(), "Số lượng"), Integer::sum);
        }
        return lines;
    }

    private void addCash(Connection c, int employeeId, int orderId, BigDecimal amount) throws SQLException {
        if (amount.signum() != 0) cashDao.addEntry(c, employeeId, orderId, amount);
    }

    private boolean paidIntoDrawer(Connection c, Order o) throws SQLException {
        return "CASH".equals(o.paymentMethod()) && !(o.online() && onlineOrderDao.hasTrackingCode(c, o.id()));
    }

    /** Tiền hàng khách thực trả, là số được tính điểm: không gồm phí giao hàng và phần đã hoàn. */
    private static BigDecimal goodsPaid(Order o) {
        return o.totalAmount().subtract(o.discount()).subtract(o.refundedAmount());
    }

    static BigDecimal totalOf(List<OrderItem> items) {
        return items.stream().map(OrderItem::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<OrderItem> sortedByProduct(List<OrderItem> items) {
        return items.stream().sorted(Comparator.comparing(OrderItem::productId)).toList();
    }

    /** Hệ số tích điểm theo hạng khách có trước hóa đơn {@code orderId}. */
    private BigDecimal rateBefore(Connection c, int customerId, int orderId) throws SQLException {
        return loyalty.tierFor(customerDao.spentBefore(c, customerId, orderId)).rate();
    }

    /** Giờ phút giây + 3 số tăng dần, nên các đơn trong cùng một giây không bao giờ trùng mã. */
    static String newCode() {
        return "HD" + LocalDateTime.now().format(CODE_FMT) + "%03d".formatted(Math.floorMod(CODE_SEQUENCE.getAndIncrement(), 1000));
    }
}
