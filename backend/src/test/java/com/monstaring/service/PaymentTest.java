package com.monstaring.service;

import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.CloseShiftRequest;
import com.monstaring.dto.OpenShiftRequest;
import com.monstaring.dto.ReturnRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.CashShift;
import com.monstaring.model.Order;
import com.monstaring.model.PaymentQr;
import com.monstaring.model.Role;
import com.monstaring.model.Shipment;
import com.monstaring.security.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

/** Mã QR, trả hàng một phần và ca thu ngân. Giá mẫu: sản phẩm 1 = 420.000 đ, sản phẩm 2 = 135.000 đ. */
@TestPropertySource(properties = {"vietqr.bank=Vietcombank", "vietqr.account-number=0123456789"})
class PaymentTest extends DatabaseTest {

    private static final int CUSTOMER = 1, MANAGER = 2, CASHIER = 3;

    @Autowired OrderService orders;
    @Autowired ShopService shop;
    @Autowired CashShiftService shifts;
    @Autowired ReportService reports;

    @BeforeEach
    void clean() throws Exception {
        execute("DELETE FROM cash_shifts");
        execute("UPDATE customers SET loyalty_points = 0");
        execute("UPDATE products SET price = CASE id WHEN 1 THEN 420000 ELSE 135000 END WHERE id IN (1, 2)");
    }

    // ---------- Trả hàng ----------

    @Test
    void returningOneItemLeavesTheRest() throws Exception {
        Order o = sell("CASH", 0, line(PRODUCT, 2), line(OTHER_PRODUCT, 3));
        int points = points();
        Order after = giveBack(o, "CASH", line(OTHER_PRODUCT, 1));

        assertMoney(135_000, after.refundedAmount());
        assertEquals("PAID", after.status());
        assertMoney(o.finalAmount().intValue(), after.finalAmount());
        assertEquals(List.of(0, 1), after.items().stream().map(i -> i.returnedQuantity()).toList());
        assertEquals(List.of(2, 3), after.items().stream().map(i -> i.quantity()).toList());
        assertEquals(18, stock(PRODUCT));
        assertEquals(18, stock(OTHER_PRODUCT));
        assertEquals(124, points);
        assertEquals(111, points(), "1.245.000 − 135.000 = 1.110.000 đ");
        assertEquals(1, after.returns().size());
        assertEquals("lỗi", after.returns().getFirst().reason());
    }

    @Test
    void returningPieceByPieceRefundsExactlyWhatWasPaid() throws Exception {
        Order o = sell("CASH", 100_001, line(PRODUCT, 1), line(OTHER_PRODUCT, 7));
        for (int i = 1; i <= 7; i++) {
            int refunded = giveBack(o, "CASH", line(OTHER_PRODUCT, 1)).refundedAmount().intValue();
            assertEquals(0, refunded % 1000, "tiền hoàn phải chẵn nghìn");
            assertEquals(i * 135_000 * (1 - 100_001 / 1_365_000.0), refunded, 500);
        }
        Order after = giveBack(o, "TRANSFER", line(PRODUCT, 1));
        assertEquals(0, o.finalAmount().compareTo(after.refundedAmount()), "tổng hoàn phải bằng đúng số đã thu");
        assertEquals(0, points());
        assertEquals(20, stock(PRODUCT));
        ApiException e = assertThrows(ApiException.class, () -> giveBack(o, "CASH", line(PRODUCT, 1)));
        assertEquals(409, e.getStatus());
    }

    @Test
    void cannotReturnMoreThanBought() throws Exception {
        Order o = sell("CASH", 0, line(PRODUCT, 2));
        assertThrows(ApiException.class, () -> giveBack(o, "CASH", line(PRODUCT, 3)));
        assertThrows(ApiException.class, () -> giveBack(o, "CASH", line(PRODUCT, 2), line(PRODUCT, 1)), "hai dòng cùng sản phẩm");
        assertThrows(ApiException.class, () -> giveBack(o, "CASH", line(OTHER_PRODUCT, 1)), "món không có trong hóa đơn");
        assertThrows(ApiException.class, () -> giveBack(o, "CASH"));
        assertEquals(0, count("order_returns"));
        assertEquals(18, stock(PRODUCT));
    }

    @Test
    void sameItemIsNotReturnedTwiceAtOnce() throws Exception {
        Order o = sell("CASH", 0, line(PRODUCT, 3));
        long done = together(10, () -> giveBack(o, "CASH", line(PRODUCT, 1))).stream().filter(e -> e == null).count();
        assertEquals(3, done);
        assertEquals(20, stock(PRODUCT));
        assertMoney(1_260_000, orders.get(o.id()).refundedAmount());
    }

    @Test
    void resentReturnCountsOnce() throws Exception {
        Order o = sell("CASH", 0, line(PRODUCT, 3));
        var request = new ReturnRequest(List.of(line(PRODUCT, 1)), "CASH", null, "gui-lai");
        together(5, () -> orders.returnItems(o.id(), request, EMPLOYEE));
        assertEquals(1, count("order_returns"));
    }

    @Test
    void cancelAfterPartialReturnOnlyReversesTheRest() throws Exception {
        shifts.open(new OpenShiftRequest(BigDecimal.ZERO), EMPLOYEE);
        Order o = sell("CASH", 0, line(PRODUCT, 3));
        // Trả hàng và hủy cùng lúc: thứ tự nào cũng phải ra cùng kết quả
        together(2, new Callable<Object>() {
            final java.util.concurrent.atomic.AtomicInteger n = new java.util.concurrent.atomic.AtomicInteger();
            public Object call() throws Exception {
                return n.getAndIncrement() == 0 ? giveBack(o, "CASH", line(PRODUCT, 1))
                        : orders.changeStatus(o.id(), "CANCELLED", null, EMPLOYEE);
            }
        });
        assertEquals("CANCELLED", orders.get(o.id()).status());
        assertEquals(20, stock(PRODUCT));
        assertEquals(0, points());
        assertMoney(0, shifts.current(EMPLOYEE).orElseThrow().expectedCash());
        assertThrows(ApiException.class, () -> giveBack(o, "CASH", line(PRODUCT, 1)), "đã hủy thì không trả được nữa");
    }

    @Test
    void reportSubtractsReturns() throws Exception {
        Order o = sell("CASH", 0, line(PRODUCT, 2), line(OTHER_PRODUCT, 1));
        giveBack(o, "CASH", line(PRODUCT, 1), line(OTHER_PRODUCT, 1));
        Map<String, Object> r = reports.sales(LocalDate.now(), LocalDate.now());
        assertMoney(420_000, (BigDecimal) ((Map<?, ?>) r.get("summary")).get("revenue"));
        assertMoney(420_000, (BigDecimal) ((Map<?, ?>) ((List<?>) r.get("byDay")).getFirst()).get("revenue"));
        List<?> top = (List<?>) r.get("topProducts");
        assertEquals(1, top.size(), "món đã trả hết không còn trong bảng bán chạy");
        assertEquals(1, ((Map<?, ?>) top.getFirst()).get("quantity"));
    }

    @Test
    void bestSellersComeFromRealSales() throws Exception {
        sell("CASH", 0, line(PRODUCT, 4));
        Order o = sell("CASH", 0, line(OTHER_PRODUCT, 6));
        assertEquals(List.of(OTHER_PRODUCT), bestSellers());
        giveBack(o, "CASH", line(OTHER_PRODUCT, 2));
        assertEquals(List.of(), bestSellers(), "trả lại còn 4 thì thôi bán chạy");
    }

    private List<Integer> bestSellers() throws Exception {
        return shop.products().stream().filter(p -> p.bestSeller()).map(p -> p.id()).toList();
    }

    // ---------- Ca thu ngân ----------

    @Test
    void shiftCountsOnlyItsOwnCash() throws Exception {
        sell("CASH", 0, line(PRODUCT, 1));                      // trước khi mở ca
        shifts.open(new OpenShiftRequest(new BigDecimal(500_000)), EMPLOYEE);
        Order cash = sell("CASH", 20_000, line(PRODUCT, 1));    // +400.000
        Order transfer = sell("QR", 0, line(PRODUCT, 1));       // không phải tiền mặt
        sell("CARD", 0, line(PRODUCT, 1));
        orders.checkout(request("CASH", 0, null, null, line(PRODUCT, 1)), CASHIER);   // ngăn tiền của người khác
        giveBack(transfer, "CASH", line(PRODUCT, 1));           // −420.000: chuyển khoản nhưng trả lại tiền mặt
        giveBack(cash, "TRANSFER", line(PRODUCT, 1));           // hoàn chuyển khoản, ngăn tiền không đổi

        CashShift now = shifts.current(EMPLOYEE).orElseThrow();
        assertMoney(400_000, now.cashIn());
        assertMoney(420_000, now.cashOut());
        assertMoney(480_000, now.expectedCash());

        CashShift closed = shifts.close(now.id(), new CloseShiftRequest(new BigDecimal(470_000), "lẻ"), session(EMPLOYEE, Role.CASHIER));
        assertMoney(-10_000, closed.difference());
        assertTrue(shifts.current(EMPLOYEE).isEmpty());
        sell("CASH", 0, line(PRODUCT, 1));
        assertMoney(480_000, shifts.list(LocalDate.now(), LocalDate.now(), session(EMPLOYEE, Role.CASHIER)).getFirst().expectedCash());
    }

    @Test
    void onlyOwnerOrManagerClosesShiftAndOnlyOnce() throws Exception {
        CashShift s = shifts.open(new OpenShiftRequest(BigDecimal.ZERO), CASHIER);
        assertThrows(ApiException.class, () -> shifts.open(new OpenShiftRequest(BigDecimal.ZERO), CASHIER), "mỗi người một ca");
        var zero = new CloseShiftRequest(BigDecimal.ZERO, null);
        assertThrows(ApiException.class, () -> shifts.close(s.id(), zero, session(4, Role.CASHIER)));
        assertTrue(shifts.list(LocalDate.now(), LocalDate.now(), session(4, Role.CASHIER)).isEmpty(), "không xem được ca người khác");
        assertEquals(1, shifts.list(LocalDate.now(), LocalDate.now(), session(MANAGER, Role.MANAGER)).size());
        long done = together(5, () -> shifts.close(s.id(), zero, session(MANAGER, Role.MANAGER))).stream().filter(e -> e == null).count();
        assertEquals(1, done);
    }

    @Test
    void salesDuringClosingAreNeverLost() throws Exception {
        for (int round = 0; round < 5; round++) {
            execute("UPDATE products SET stock_quantity = 100");
            CashShift s = shifts.open(new OpenShiftRequest(BigDecimal.ZERO), EMPLOYEE);
            var n = new java.util.concurrent.atomic.AtomicInteger();
            CashShift[] closed = new CashShift[1];
            var errors = together(12, () -> n.getAndIncrement() == 6
                    ? closed[0] = shifts.close(s.id(), new CloseShiftRequest(BigDecimal.ZERO, null), session(EMPLOYEE, Role.CASHIER))
                    : sell("CASH", 0, line(PRODUCT, 1)));
            assertTrue(errors.stream().allMatch(e -> e == null), errors.toString());
            assertEquals(closed[0].expectedCash().intValue(), number("SELECT COALESCE(sum(amount), 0) FROM cash_entries WHERE shift_id = " + s.id()),
                    "số lúc chốt phải bằng số ghi trong ca về sau");
        }
        assertEquals(count("orders"), count("cash_entries"));
    }

    @Test
    void deliveredCashGoesToDrawerUnlessCarrierCollectsIt() throws Exception {
        shifts.open(new OpenShiftRequest(BigDecimal.ZERO), EMPLOYEE);
        int own = online("0911000001"), carrier = online("0911000002");
        shop.updateShipment(own, new Shipment("Cửa hàng tự giao", null, null, null));
        shop.updateShipment(carrier, new Shipment("GHN", null, "ABC123", null));
        orders.changeStatus(own, "PAID", null, EMPLOYEE);
        orders.changeStatus(carrier, "PAID", null, EMPLOYEE);
        assertMoney(445_000, shifts.current(EMPLOYEE).orElseThrow().expectedCash());
        orders.changeStatus(own, "CANCELLED", "khách trả", EMPLOYEE);
        orders.changeStatus(carrier, "CANCELLED", "khách trả", EMPLOYEE);
        assertMoney(0, shifts.current(EMPLOYEE).orElseThrow().expectedCash());
    }

    // ---------- Mã QR ----------

    @Test
    void invoiceKeepsTheCodeCustomerTransferredWith() throws Exception {
        PaymentQr qr = orders.newPaymentQr(new BigDecimal(420_000));
        execute("UPDATE products SET price = 430000 WHERE id = 1");
        var sale = request("QR", 0, qr.code(), qr.amount(), line(PRODUCT, 1));
        assertEquals(409, assertThrows(ApiException.class, () -> orders.checkout(sale, EMPLOYEE), "giá vừa đổi").getStatus());
        assertEquals(20, stock(PRODUCT));
        execute("UPDATE products SET price = 420000 WHERE id = 1");
        assertEquals(qr.code(), orders.checkout(sale, EMPLOYEE).code());
        assertThrows(java.sql.SQLException.class, () -> orders.checkout(sale, EMPLOYEE), "một mã chỉ dùng cho một hóa đơn");
        assertEquals(19, stock(PRODUCT));
        assertThrows(ApiException.class, () -> orders.checkout(request("QR", 0, "HD1", null, line(PRODUCT, 1)), EMPLOYEE));
    }

    @Test
    void onlineOrderQrIncludesShippingUntilPaid() throws Exception {
        int id = online("0911000003");
        PaymentQr qr = orders.paymentQr(id);
        assertMoney(445_000, qr.amount());
        assertEquals(orders.get(id).code(), qr.code());
        orders.changeStatus(id, "PAID", null, EMPLOYEE);
        assertThrows(ApiException.class, () -> orders.paymentQr(id));
    }

    // ---------- Helper ----------

    private Order sell(String method, int discount, CheckoutRequest.Line... lines) throws Exception {
        return orders.checkout(request(method, discount, null, null, lines), EMPLOYEE);
    }

    private Order giveBack(Order o, String method, CheckoutRequest.Line... lines) throws Exception {
        return orders.returnItems(o.id(), new ReturnRequest(List.of(lines), method, "lỗi", null), EMPLOYEE);
    }

    private int online(String phone) throws Exception {
        return shop.placeOrder(new ShopOrderRequest("Khách", phone, "1 Đường A", null, "CASH", null, List.of(line(PRODUCT, 1)), null, null)).orderId();
    }

    private static CheckoutRequest request(String method, int discount, String code, BigDecimal expected, CheckoutRequest.Line... lines) {
        return new CheckoutRequest(CUSTOMER, List.of(lines), new BigDecimal(discount), method, null, null, code, expected, null, null);
    }

    private static CheckoutRequest.Line line(int product, int quantity) { return new CheckoutRequest.Line(product, quantity); }

    private static Session session(int employeeId, Role role) {
        return new Session("t", employeeId, "nv", "NV", role, false);
    }

    private int points() throws Exception { return number("SELECT loyalty_points FROM customers WHERE id = " + CUSTOMER); }

    private static void assertMoney(int expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "cần " + expected + ", nhận " + actual);
    }

    /** Chạy cùng lúc trên nhiều luồng, trả về lỗi của từng lần (null là thành công). */
    private static List<Exception> together(int times, Callable<?> work) throws Exception {
        try (var pool = Executors.newFixedThreadPool(times)) {
            var futures = new java.util.ArrayList<Future<?>>();
            for (int i = 0; i < times; i++) futures.add(pool.submit(work));
            var errors = new java.util.ArrayList<Exception>();
            for (Future<?> f : futures) {
                try { f.get(); errors.add(null); }
                catch (java.util.concurrent.ExecutionException e) { errors.add((Exception) e.getCause()); }
            }
            return errors;
        }
    }
}
