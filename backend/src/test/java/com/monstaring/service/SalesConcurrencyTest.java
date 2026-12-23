package com.monstaring.service;

import com.monstaring.db.Database;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.OrderUpdate;
import com.monstaring.model.Shipment;
import com.monstaring.model.StatusStep;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Nhiều người mua / bán cùng lúc trên PostgreSQL thật. Chỉ chạy khi có biến môi trường TEST_DB_URL
 * (vd. jdbc:postgresql://localhost:5432/pet_shop_db, cùng DB_USERNAME và DB_PASSWORD).
 * Test tạo một schema riêng rồi xóa đi, không đụng tới các bảng đang có trong database đó.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:postgresql:.+")
@SpringBootTest
@DirtiesContext
class SalesConcurrencyTest {

    private static final String SCHEMA = "monstaring_test_" + ProcessHandle.current().pid();
    private static final int PRODUCT = 1, OTHER_PRODUCT = 2, EMPLOYEE = 2;

    @Autowired OrderService orders;
    @Autowired ShopService shop;
    @Autowired Database db;

    @DynamicPropertySource
    static void useOwnSchema(DynamicPropertyRegistry registry) throws Exception {
        try (Connection c = connect()) {
            c.createStatement().execute("CREATE SCHEMA " + SCHEMA);
            c.createStatement().execute("SET search_path TO " + SCHEMA);
            for (String file : List.of("01_schema.sql", "02_seed.sql", "03_online_shop.sql", "04_delivery.sql")) {
                c.createStatement().execute(Files.readString(Path.of("../database", file)));
            }
        }
        String url = System.getenv("TEST_DB_URL");
        registry.add("spring.datasource.url", () -> url + (url.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA);
        registry.add("shop.shipping-fee", () -> "25000");
        registry.add("shop.free-shipping-from", () -> "500000");
    }

    @AfterAll
    static void dropSchema() throws Exception {
        try (Connection c = connect()) {
            c.createStatement().execute("DROP SCHEMA " + SCHEMA + " CASCADE");
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(System.getenv("TEST_DB_URL"),
                System.getenv().getOrDefault("DB_USERNAME", "postgres"), System.getenv().getOrDefault("DB_PASSWORD", "postgres"));
    }

    @BeforeEach
    void reset() throws SQLException {
        execute("DELETE FROM orders");
        execute("DELETE FROM inventory_transactions");
        execute("UPDATE products SET stock_quantity = 20");
        execute("DELETE FROM customers WHERE id > 3");
    }

    @Test
    void sellsExactlyWhatIsInStock() throws Exception {
        var results = together(30, i -> () -> orders.checkout(sale(null, 1), EMPLOYEE));
        assertEquals(20, results.stream().filter(r -> r == null).count());
        assertEquals(10, results.stream().filter(r -> r != null && r.getStatus() == 409).count());
        assertEquals(0, stock(PRODUCT));
    }

    @Test
    void posAndOnlineOrdersInOppositeOrderDoNotDeadlock() throws Exception {
        var ab = List.of(new CheckoutRequest.Line(PRODUCT, 2), new CheckoutRequest.Line(OTHER_PRODUCT, 2));
        var results = together(16, i -> i % 2 == 0
                ? () -> orders.checkout(new CheckoutRequest(null, ab, null, "CASH", null, null), EMPLOYEE)
                : () -> shop.placeOrder(online("09110000" + (10 + i), null, ab.reversed())));
        assertEquals(10, results.stream().filter(r -> r == null).count());
        assertEquals(0, stock(PRODUCT));
        assertEquals(0, stock(OTHER_PRODUCT));
    }

    @Test
    void resentPosCheckoutIsSoldOnce() throws Exception {
        var results = together(10, i -> () -> orders.checkout(sale("lan-1", 1), EMPLOYEE));
        assertTrue(results.stream().allMatch(r -> r == null));
        assertEquals(1, count("orders"));
        assertEquals(19, stock(PRODUCT));

        orders.checkout(sale("lan-2", 1), EMPLOYEE);
        assertEquals(2, count("orders"), "mã khác là một lần bán khác");
    }

    @Test
    void failedCheckoutCanBeRetriedWithSameId() throws Exception {
        assertThrows(ApiException.class, () -> orders.checkout(sale("thieu-hang", 21), EMPLOYEE));
        execute("UPDATE products SET stock_quantity = 50");
        orders.checkout(sale("thieu-hang", 21), EMPLOYEE);
        assertEquals(29, stock(PRODUCT));
    }

    @Test
    void resentOnlineOrderIsPlacedOnce() throws Exception {
        execute("UPDATE products SET stock_quantity = 1");   // chỉ đủ cho một đơn: lần gửi lại không được báo hết hàng
        String token = "a".repeat(32);
        var line = List.of(new CheckoutRequest.Line(PRODUCT, 1));
        var results = together(10, i -> () -> shop.placeOrder(online("0912000000", token, line)));
        assertTrue(results.stream().allMatch(r -> r == null), results.toString());
        assertEquals(1, count("orders"));
        assertEquals(0, stock(PRODUCT));
    }

    @Test
    void pendingLimitHoldsUnderConcurrency() throws Exception {
        var line = List.of(new CheckoutRequest.Line(PRODUCT, 1));
        var results = together(10, i -> () -> shop.placeOrder(online("0913000000", null, line)));
        assertEquals(3, results.stream().filter(r -> r == null).count());
        assertEquals(17, stock(PRODUCT));
    }

    @Test
    void expiredOrdersReturnStockExactlyOnce() throws Exception {
        var line = List.of(new CheckoutRequest.Line(PRODUCT, 2));
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < 6; i++) ids.add(shop.placeOrder(online("091400000" + i, null, line)).orderId());
        execute("UPDATE orders SET created_at = now() - interval '100 hours' WHERE id <> " + ids.getLast());
        assertEquals(8, stock(PRODUCT));

        // Tự hủy chạy ở nhiều nơi, đúng lúc nhân viên hoàn tất một đơn
        together(5, i -> i == 0 ? () -> orders.changeStatus(ids.getFirst(), "PAID", null, EMPLOYEE) : () -> shop.cancelExpired());

        String first = shop.get(ids.getFirst()).status();
        assertEquals("PAID".equals(first) ? 16 : 18, stock(PRODUCT));
        assertEquals("CANCELLED", shop.get(ids.get(1)).status());
        assertEquals("PENDING", shop.get(ids.getLast()).status(), "đơn chưa quá hạn thì giữ nguyên");
    }

    @Test
    void confirmedOrderIsNeverAutoCancelled() throws Exception {
        var line = List.of(new CheckoutRequest.Line(PRODUCT, 1));
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) ids.add(shop.placeOrder(online("091500000" + i, null, line)).orderId());
        execute("UPDATE orders SET created_at = now() - interval '100 hours'");

        // Nhân viên xác nhận từng đơn đúng lúc tác vụ tự hủy đang chạy
        var results = together(13, i -> i < 10
                ? () -> orders.changeStatus(ids.get(i), "CONFIRMED", null, EMPLOYEE) : () -> shop.cancelExpired());
        int confirmed = 0;
        for (int i = 0; i < 10; i++) {
            boolean ok = results.get(i) == null;
            assertEquals(ok ? "CONFIRMED" : "CANCELLED", shop.get(ids.get(i)).status());
            if (ok) confirmed++;
        }
        assertEquals(20 - confirmed, stock(PRODUCT));

        assertEquals(0, shop.cancelExpired(), "đơn đã xác nhận không còn hạn tự hủy");
    }

    @Test
    void orderGoesThroughDeliverySteps() throws Exception {
        var placed = shop.placeOrder(online("0916000000", null, List.of(new CheckoutRequest.Line(OTHER_PRODUCT, 2))));
        int id = placed.orderId();
        assertEquals(new BigDecimal(25_000), placed.shippingFee());
        assertEquals(new BigDecimal(44_000 + 25_000), placed.finalAmount());

        orders.changeStatus(id, "CONFIRMED", null, EMPLOYEE);
        assertThrows(ApiException.class, () -> shop.cancel(placed.trackingToken()), "đã xác nhận thì khách phải gọi cửa hàng");
        assertThrows(ApiException.class, () -> orders.delete(id), "đơn chưa xong thì không ẩn được");
        orders.changeStatus(id, "SHIPPING", null, EMPLOYEE);
        assertThrows(ApiException.class, () -> orders.changeStatus(id, "CONFIRMED", null, EMPLOYEE), "không đi lùi");
        orders.changeStatus(id, "PAID", null, EMPLOYEE);
        assertEquals(4, number("SELECT loyalty_points FROM customers WHERE phone = '0916000000'"), "phí giao không tính điểm");
        assertEquals(List.of("PENDING", "CONFIRMED", "SHIPPING", "PAID"),
                shop.track(placed.trackingToken()).history().stream().map(StatusStep::status).toList());

        orders.changeStatus(id, "CANCELLED", "Khách trả hàng", EMPLOYEE);
        assertEquals("Khách trả hàng", shop.track(placed.trackingToken()).cancelReason());
        assertEquals(0, number("SELECT loyalty_points FROM customers WHERE phone = '0916000000'"));
        assertEquals(20, stock(OTHER_PRODUCT));
        assertThrows(ApiException.class, () -> orders.changeStatus(id, "PAID", null, EMPLOYEE), "đã hủy thì thôi");
    }

    @Test
    void cancellingAtAnyStepReturnsStockOnce() throws Exception {
        var line = List.of(new CheckoutRequest.Line(PRODUCT, 3));
        for (String step : List.of("PENDING", "CONFIRMED", "SHIPPING", "PAID")) {
            int id = shop.placeOrder(online("0917000000", null, line)).orderId();
            orders.changeStatus(id, step, null, EMPLOYEE);
            assertEquals(17, stock(PRODUCT));
            together(6, i -> () -> orders.changeStatus(id, "CANCELLED", "thử", EMPLOYEE));
            assertEquals(20, stock(PRODUCT), "hủy ở bước " + step);
        }
    }

    @Test
    void customerSeesShipmentAndProgress() throws Exception {
        var placed = shop.placeOrder(online("0919000000", null, List.of(new CheckoutRequest.Line(PRODUCT, 1))));
        int id = placed.orderId();
        assertNull(placed.shipment());
        assertThrows(ApiException.class, () -> shop.updateShipment(id, new Shipment("GHN", null, null, "javascript:alert(1)")));

        shop.updateShipment(id, new Shipment(" GHN ", "", "GHN123", "https://example.com/GHN123"));
        shop.addUpdate(id, "Đã lấy hàng", EMPLOYEE);
        shop.addUpdate(id, "Đang trên đường giao", EMPLOYEE);
        var seen = shop.track(placed.trackingToken());
        assertEquals(new Shipment("GHN", null, "GHN123", "https://example.com/GHN123"), seen.shipment());
        assertEquals(List.of("Đang trên đường giao", "Đã lấy hàng"), seen.updates().stream().map(OrderUpdate::message).toList());

        orders.changeStatus(id, "PAID", null, EMPLOYEE);
        assertThrows(ApiException.class, () -> shop.addUpdate(id, "muộn", EMPLOYEE), "đơn xong thì thôi cập nhật");
        assertThrows(ApiException.class, () -> shop.updateShipment(id, new Shipment("GHTK", null, null, null)));
    }

    @Test
    void largeOrderShipsFree() throws Exception {
        var o = shop.placeOrder(online("0918000000", null, List.of(new CheckoutRequest.Line(PRODUCT, 2))));
        assertEquals(0, o.shippingFee().signum());
        assertEquals(new BigDecimal(840_000), o.finalAmount());
    }

    // ---------- Helper ----------

    private static CheckoutRequest sale(String requestId, int quantity) {
        return new CheckoutRequest(null, List.of(new CheckoutRequest.Line(PRODUCT, quantity)), null, "CASH", null, requestId);
    }

    private static ShopOrderRequest online(String phone, String token, List<CheckoutRequest.Line> lines) {
        return new ShopOrderRequest("Khách", phone, "Hà Nội", null, "CASH", null, lines, token);
    }

    /** Chạy n việc cùng xuất phát; mỗi phần tử kết quả là null nếu thành công, hoặc lỗi nghiệp vụ. */
    private static List<ApiException> together(int n, IntFunction<Callable<?>> work) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<ApiException> results = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(n)) {
            List<Future<ApiException>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Callable<?> job = work.apply(i);
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        job.call();
                        return null;
                    } catch (ApiException e) {
                        return e;
                    }
                }));
            }
            start.countDown();
            for (var f : futures) results.add(f.get());
        }
        return results;
    }

    private void execute(String sql) throws SQLException {
        db.run(c -> c.createStatement().executeUpdate(sql));
    }

    private int stock(int productId) throws SQLException {
        return number("SELECT stock_quantity FROM products WHERE id = " + productId);
    }

    private int count(String table) throws SQLException {
        return number("SELECT count(*) FROM " + table);
    }

    private int number(String sql) throws SQLException {
        return db.run(c -> {
            var rs = c.createStatement().executeQuery(sql);
            rs.next();
            return rs.getInt(1);
        });
    }
}
