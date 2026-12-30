package com.monstaring.service;

import com.monstaring.carrier.GhtkTracker;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.CarrierInfo;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.OrderUpdate;
import com.monstaring.model.Shipment;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

/** Tự cập nhật từ hãng vận chuyển, với GHTK và TrackingMore giả lập theo định dạng trong tài liệu của họ. */
class CarrierSyncTest extends DatabaseTest {

    private static HttpServer server;
    private static final Map<String, String> ghtkOrders = new ConcurrentHashMap<>();       // mã vận đơn → JSON của "order"
    private static final Map<String, String> trackingMore = new ConcurrentHashMap<>();     // mã vận đơn → delivery_status
    private static final List<String> requests = new CopyOnWriteArrayList<>();

    @Autowired OrderService orders;
    @Autowired ShopService shop;
    @Autowired CarrierSync sync;
    private int phone;

    @DynamicPropertySource
    static void fakeCarriers(DynamicPropertyRegistry registry) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/services/shipment/v2/", ex -> {
            String code = ex.getRequestURI().getPath().substring("/services/shipment/v2/".length());
            requests.add("GHTK " + code + " " + ex.getRequestHeaders().getFirst("Token"));
            String order = ghtkOrders.get(code);
            if (order == null) reply(ex, "{\"success\":false,\"message\":\"Không tìm thấy đơn hàng\"}");
            else reply(ex, "{\"success\":true,\"message\":\"\",\"order\":" + order + "}");
        });
        server.createContext("/v4/trackings/", ex -> {
            requests.add("TM " + ex.getRequestMethod() + " " + ex.getRequestURI().getPath() + " " + ex.getRequestURI().getQuery()
                    + " " + ex.getRequestHeaders().getFirst("Tracking-Api-Key") + " "
                    + new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            StringBuilder data = new StringBuilder();
            trackingMore.forEach((code, status) -> data.append(data.isEmpty() ? "" : ",")
                    .append("{\"tracking_number\":\"%s\",\"delivery_status\":\"%s\"}".formatted(code, status)));
            reply(ex, "{\"meta\":{\"code\":200},\"data\":[" + data + "]}");
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        registry.add("ghtk.base-url", () -> url);
        registry.add("ghtk.token", () -> "token-ghtk");
        registry.add("trackingmore.base-url", () -> url);
        registry.add("trackingmore.api-key", () -> "key-tm");
    }

    private static void reply(HttpExchange ex, String json) throws IOException {
        try (ex) {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "application/json");
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
        }
    }

    @AfterAll
    static void stopServer() { server.stop(0); }

    @BeforeEach
    void clear() {
        ghtkOrders.clear();
        trackingMore.clear();
        requests.clear();
    }

    @Test
    void ghtkWebhookMovesOrderToDelivered() throws Exception {
        OnlineOrder o = confirmed("GHTK", "17373471");
        ghtk("S1.A1.17373471", "", 12);
        assertEquals("CONFIRMED", status(o), "đang đến lấy thì hàng vẫn ở cửa hàng");
        ghtk("S1.A1.17373471", "", 123);
        assertEquals("CONFIRMED", status(o), "shipper báo tạm thì chưa đổi trạng thái");
        ghtk("S1.A1.17373471", "", 3);
        assertEquals("SHIPPING", status(o));
        ghtk("S1.A1.17373471", "", 4);
        ghtk("S1.A1.17373471", "", 45);
        assertEquals("SHIPPING", status(o), "shipper báo tạm thì chưa hoàn tất");
        ghtk("S1.A1.17373471", "", 5);
        assertEquals("PAID", status(o));
        assertEquals(List.of("GHTK đã giao hàng", "GHTK: shipper báo đã giao hàng", "GHTK đang giao hàng tới bạn",
                        "GHTK đã lấy hàng", "GHTK: shipper báo đã lấy hàng", "GHTK đang đến lấy hàng"),
                shop.track(o.trackingToken()).updates().stream().map(OrderUpdate::message).toList());
        assertFalse(ghtk("S1.A1.17373471", "", 5), "GHTK gửi lại sau khi đơn đã xong");
        assertEquals(1, number("SELECT count(*) FROM online_order_history WHERE status = 'PAID'"));
    }

    @Test
    void partialDeliveryWaitsForStaff() throws Exception {
        OnlineOrder o = confirmed("GHTK", "444");
        sync.receiveGhtk("444", "", GhtkTracker.event(5, null, null, 445_000L, true).orElseThrow());
        assertEquals("SHIPPING", status(o));
        assertEquals("GHTK đã giao một phần đơn hàng", shop.get(o.orderId()).attention());
        ghtkOrders.put("444", "{\"status\":\"5\",\"modified\":\"2026-12-22 10:00:00\",\"pick_money\":445000}");
        sync.poll();
        assertEquals("SHIPPING", status(o), "lần tự kiểm tra sau không được hoàn tất đơn giao một phần");
    }

    @Test
    void completesOnlyWhenCollectedMoneyMatches() throws Exception {
        OnlineOrder wrong = confirmed("GHTK", "S1.555"), right = confirmed("GHTK", "S1.556");
        ghtkOrders.put("S1.555", "{\"status\":\"5\",\"pick_money\":100000}");
        ghtkOrders.put("S1.556", "{\"status\":\"5\",\"pick_money\":" + right.finalAmount() + "}");
        sync.poll();
        assertEquals("PAID", status(right));
        assertEquals("SHIPPING", status(wrong));
        assertEquals("GHTK đã giao, thu hộ 100.000 đ nhưng đơn là 445.000 đ. Kiểm tra rồi bấm hoàn tất.",
                shop.get(wrong.orderId()).attention());
    }

    @Test
    void ordersCanBeFoundByShopOrderCode() throws Exception {
        OnlineOrder o = confirmed(null, null);
        assertTrue(ghtk("S1.A1.999", o.code(), 3));
        assertEquals(new Shipment("GHTK", null, "S1.A1.999", null), shop.get(o.orderId()).shipment());
        assertFalse(ghtk("S1.A1.000", "HD-khac", 3));
    }

    @Test
    void returnedGoodsAskStaffInsteadOfCancelling() throws Exception {
        OnlineOrder o = confirmed("GHTK", "111");
        ghtk("111", "", 4);
        int held = stock(PRODUCT);
        ghtk("111", "", 20);
        ghtk("111", "", 21);
        assertEquals("SHIPPING", status(o));
        assertEquals(held, stock(PRODUCT), "chưa nhận lại hàng thì chưa cộng kho");
        assertEquals("GHTK đã trả hàng về cửa hàng", shop.get(o.orderId()).attention());
        assertNull(shop.track(o.trackingToken()).attention(), "khách không thấy phần nhắc nhân viên");
    }

    @Test
    void simultaneousDuplicateWebhooksCountOnce() throws Exception {
        OnlineOrder o = confirmed("GHTK", "222");
        try (var pool = Executors.newFixedThreadPool(8)) {
            var jobs = java.util.stream.IntStream.range(0, 8)
                    .<java.util.concurrent.Callable<Boolean>>mapToObj(i -> () -> ghtk("222", "", 5)).toList();
            for (var f : pool.invokeAll(jobs)) f.get();
        }
        assertEquals("PAID", status(o));
        assertEquals(1, shop.get(o.orderId()).updates().size());
        assertEquals(42, number("SELECT loyalty_points FROM customers WHERE phone = '" + o.phone() + "'"));
    }

    @Test
    void pollsGhtkWithToken() throws Exception {
        OnlineOrder ok = confirmed("GHTK", "S1.333"), missing = confirmed("GHTK", "S1.404"), self = confirmed("Cửa hàng tự giao", "S1.333x");
        ghtkOrders.put("S1.333", "{\"label_id\":\"S1.333\",\"status\":\"4\",\"status_text\":\"Đang giao\",\"modified\":\"2026-12-22 10:00:00\"}");
        sync.poll();
        sync.poll();
        assertEquals("SHIPPING", status(ok));
        assertEquals(1, shop.get(ok.orderId()).updates().size(), "hỏi lại cùng trạng thái không ghi trùng");
        assertEquals("CONFIRMED", status(missing));
        assertEquals("CONFIRMED", status(self));
        assertTrue(requests.contains("GHTK S1.333 token-ghtk"));
        assertTrue(requests.stream().noneMatch(r -> r.contains("333x")));
    }

    @Test
    void shopeeExpressGoesThroughTrackingMore() throws Exception {
        OnlineOrder o = confirmed("Shopee Express", "SPXVN0123");
        assertThrows(ApiException.class, () -> sync.refresh(o.orderId()), "mã mới đăng ký thì chưa có tin");
        assertTrue(requests.stream().anyMatch(r -> r.startsWith("TM POST /v4/trackings/create") && r.contains("key-tm")
                && r.contains("\"courier_code\":\"spx-vn\"") && r.contains("SPXVN0123")), requests.toString());

        requests.clear();
        trackingMore.put("spxvn0123", "pickup");
        assertEquals("SHIPPING", sync.refresh(o.orderId()).status());
        assertTrue(requests.getFirst().contains("tracking_numbers=SPXVN0123&courier_code=spx-vn"), requests.toString());
        assertEquals(1, requests.size(), "mã đã đăng ký thì không đăng ký lại");
        trackingMore.put("spxvn0123", "delivered");
        assertEquals("PAID", sync.refresh(o.orderId()).status());
    }

    @Test
    void refreshExplainsWhatIsMissing() throws Exception {
        OnlineOrder noCode = confirmed("GHTK", null), self = confirmed("Cửa hàng tự giao", "1");
        assertEquals(400, assertThrows(ApiException.class, () -> sync.refresh(noCode.orderId())).getStatus());
        assertEquals(400, assertThrows(ApiException.class, () -> sync.refresh(self.orderId())).getStatus());
        assertEquals(List.of(new CarrierInfo("GHTK", true), new CarrierInfo("Shopee Express", true)), sync.carriers());
    }

    // ---------- Helper ----------

    private OnlineOrder confirmed(String carrier, String trackingCode) throws Exception {
        OnlineOrder o = shop.placeOrder(new ShopOrderRequest("Khách", "09200000" + (10 + phone++), "Hà Nội", null, "CASH", null,
                List.of(new CheckoutRequest.Line(PRODUCT, 1)), null, null), null);
        orders.changeStatus(o.orderId(), "CONFIRMED", null, EMPLOYEE);
        if (carrier != null) shop.updateShipment(o.orderId(), new Shipment(carrier, null, trackingCode, null));
        return o;
    }

    private boolean ghtk(String label, String partnerId, int status) throws Exception {
        return sync.receiveGhtk(label, partnerId, GhtkTracker.event(status, null, "2026-12-22T10:00:00+07:00", null, false).orElseThrow());
    }

    private String status(OnlineOrder o) throws Exception { return shop.get(o.orderId()).status(); }
}
