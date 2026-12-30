package com.monstaring.service;

import com.monstaring.carrier.CarrierEvent;
import com.monstaring.carrier.CarrierEvent.Step;
import com.monstaring.carrier.CarrierTracker;
import com.monstaring.carrier.GhtkTracker;
import com.monstaring.dao.OnlineOrderDao;
import com.monstaring.dao.OnlineOrderDao.TrackedOrder;
import com.monstaring.dao.OrderDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.CarrierInfo;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.Order;
import com.monstaring.model.OrderStatus;
import com.monstaring.model.Shipment;
import com.monstaring.log.Log;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Tự cập nhật đơn online theo hãng vận chuyển: ghi mốc tiến độ cho khách, chuyển đơn sang Đang giao khi hãng
 * đã lấy hàng, và hoàn tất khi hãng chốt đã giao. Không bao giờ tự hủy: hàng bị trả về thì chỉ nhắc nhân viên,
 * vì phải nhận lại hàng rồi mới được cộng vào kho.
 */
@Service
public class CarrierSync {

    private static final Log log = Log.of(CarrierSync.class);

    private final Database db;
    private final LiveUpdates live;
    private final OnlineOrderDao dao;
    private final OrderDao orderDao;
    private final OrderService orderService;
    private final ShopService shop;
    private final List<CarrierTracker> trackers;
    private final boolean autoComplete;

    public CarrierSync(Database db, LiveUpdates live, OnlineOrderDao dao, OrderDao orderDao, OrderService orderService,
                       ShopService shop, List<CarrierTracker> trackers,
                       @Value("${delivery.auto-complete}") boolean autoComplete) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.orderDao = orderDao;
        this.orderService = orderService;
        this.shop = shop;
        this.trackers = trackers;
        this.autoComplete = autoComplete;
    }

    /** Các hãng có thể tự cập nhật, kèm việc đã nhập khóa API hay chưa. */
    public List<CarrierInfo> carriers() {
        return trackers.stream()
                .flatMap(t -> t.carriers().stream().map(name -> new CarrierInfo(name, t.configured()))).toList();
    }

    /** Chạy nền theo chu kỳ, bù cho webhook bị lỡ và cho máy chủ không có địa chỉ công khai. */
    @Scheduled(fixedDelayString = "${delivery.poll-minutes}", initialDelay = 1, timeUnit = java.util.concurrent.TimeUnit.MINUTES)
    void poll() {
        for (CarrierTracker tracker : trackers) {
            if (!tracker.configured()) continue;
            for (String carrier : tracker.carriers()) {
                try {
                    check(tracker, carrier, db.run(c -> dao.findTracked(c, carrier)));
                } catch (Exception e) {
                    log.warn("Chưa cập nhật được các đơn {}: {}", carrier, e.getMessage());
                }
            }
        }
    }

    /** Nhân viên bấm "Kiểm tra ngay" cho một đơn. */
    public OnlineOrder refresh(int orderId) throws SQLException {
        Shipment s = shop.get(orderId).shipment();
        if (s == null || s.trackingCode() == null) throw ApiException.badRequest("Đơn chưa có mã vận đơn");
        for (CarrierTracker tracker : trackers) {
            for (String carrier : tracker.carriers()) {
                if (!carrier.equalsIgnoreCase(s.carrier())) continue;
                if (!tracker.configured()) throw ApiException.conflict("Chưa nhập khóa API của " + carrier + " trong cấu hình");
                if (!check(tracker, carrier, List.of(new TrackedOrder(orderId, s.trackingCode())))) {
                    throw ApiException.conflict(carrier + " chưa có tin về mã " + s.trackingCode() + ", hãy thử lại sau");
                }
                return shop.get(orderId);
            }
        }
        throw ApiException.badRequest(s.carrier() + " chưa hỗ trợ tự cập nhật");
    }

    /** @return true nếu hãng có trả về ít nhất một trạng thái */
    private boolean check(CarrierTracker tracker, String carrier, List<TrackedOrder> orders) throws SQLException {
        if (orders.isEmpty()) return false;
        var events = tracker.track(carrier, orders.stream().map(TrackedOrder::trackingCode).collect(Collectors.toSet()));
        for (TrackedOrder o : orders) {
            CarrierEvent event = events.get(o.trackingCode());
            if (event != null) apply(o.orderId(), carrier, event);
        }
        return !events.isEmpty();
    }

    /**
     * Tin GHTK gửi tới. Tìm đơn theo mã vận đơn, hoặc theo mã đơn của cửa hàng nếu lúc tạo vận đơn có nhập.
     *
     * @return false nếu không có đơn nào đang giao khớp với tin này
     */
    public boolean receiveGhtk(String label, String partnerId, CarrierEvent event) throws SQLException {
        var orderId = db.run(c -> dao.findOpenByLabel(c, GhtkTracker.NAME, label, partnerId));
        if (orderId.isEmpty()) return false;
        apply(orderId.get(), GhtkTracker.NAME, event);
        return true;
    }

    private void apply(int orderId, String carrier, CarrierEvent event) throws SQLException {
        boolean changed;
        try {
            changed = applyOnce(orderId, carrier, event);
        } catch (ApiException e) {      // nhân viên vừa đổi trạng thái đúng lúc này: đọc lại rồi làm lại
            changed = applyOnce(orderId, carrier, event);
        }
        if (!changed) return;
        log.info("{} báo đơn #{}: {}", carrier, orderId, event.step());
        live.publish(Topic.ORDERS, Topic.PRODUCTS);
    }

    private boolean applyOnce(int orderId, String carrier, CarrierEvent event) throws SQLException {
        return db.tx(c -> {
            orderDao.lock(c, orderId);      // khóa hóa đơn trước online_orders, cùng thứ tự với đóng gói, để không deadlock
            Order order = orderDao.findById(c, orderId).orElse(null);
            if (order == null || !OrderStatus.isOpen(order.status())) return false;
            int system = dao.findSystemEmployeeId(c).orElseThrow();
            String message = event.message(carrier);
            boolean isNew = dao.addCarrierUpdate(c, orderId, event.key(carrier), message, system);
            if (!event.official()) return isNew;
            if (isNew) dao.setAttention(c, orderId, event.step().needsAttention() ? message : null);

            OrderStatus now = OrderStatus.valueOf(order.status());
            OrderStatus next = now;
            if (event.step() == Step.DELIVERED && autoComplete && canComplete(c, order, carrier, event)) next = OrderStatus.PAID;
            else if (event.step().hasGoods() && now.canBecome(OrderStatus.SHIPPING)) next = OrderStatus.SHIPPING;
            if (next != now) orderService.changeStatus(c, order, next.name(), null, system);
            return isNew || next != now;
        });
    }

    /** Hoàn tất là ghi nhận đủ tiền, nên giao một phần hoặc tiền thu hộ lệch thì để nhân viên quyết định. */
    private boolean canComplete(Connection c, Order order, String carrier, CarrierEvent event) throws SQLException {
        String partial = new CarrierEvent(Step.PARTIALLY_DELIVERED, null, null, true, null).key(carrier);
        if (dao.hasCarrierUpdate(c, order.id(), partial)) return false;
        if (event.collected() == null || order.finalAmount().compareTo(BigDecimal.valueOf(event.collected())) == 0) return true;
        dao.setAttention(c, order.id(), "%s đã giao, thu hộ %s đ nhưng đơn là %s đ. Kiểm tra rồi bấm hoàn tất."
                .formatted(carrier, vnd(event.collected()), vnd(order.finalAmount().longValue())));
        return false;
    }

    private static String vnd(long amount) { return String.format(Locale.of("vi", "VN"), "%,d", amount); }
}
