package com.monstaring.service;

import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.ProductRequest;
import com.monstaring.dto.ReturnRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Order;
import com.monstaring.model.Product;
import com.monstaring.model.Voucher;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

/** Đổi điểm, hạng thành viên, mã khuyến mãi và giá giảm. Giá trong test: sản phẩm 1 = 420.000 đ, sản phẩm 2 = 135.000 đ. */
class LoyaltyTest extends DatabaseTest {

    private static final int CUSTOMER = 1, OTHER_CUSTOMER = 2;

    @Autowired OrderService orders;
    @Autowired ShopService shop;
    @Autowired VoucherService vouchers;
    @Autowired CustomerService customers;
    @Autowired ProductService products;

    @BeforeEach
    void clean() throws Exception {
        execute("DELETE FROM vouchers");
        execute("DELETE FROM point_entries");
        execute("UPDATE customers SET loyalty_points = 1000");
        execute("UPDATE products SET sale_price = NULL, sale_ends_on = NULL, price = CASE id WHEN 1 THEN 420000 ELSE 135000 END WHERE id IN (1, 2)");
    }

    // ---------- Đổi điểm ----------

    @Test
    void pointsPayForPartOfTheInvoice() throws Exception {
        Order o = sell(200, null, line(PRODUCT, 1));
        assertMoney(20_000, o.discount());
        assertMoney(20_000, o.pointsDiscount());
        assertMoney(400_000, o.finalAmount());
        assertEquals(40, o.pointsEarned());
        assertEquals(1000 - 200 + 40, points());
        var log = customers.history(CUSTOMER).points();
        assertEquals(List.of(40, -200), log.stream().map(p -> p.change()).toList());
        assertEquals(List.of(840, 800), log.stream().map(p -> p.balance()).toList());
        assertEquals(o.code(), log.getFirst().orderCode());
    }

    @Test
    void cancellingGivesBackExactlyThePointsUsed() throws Exception {
        Order o = sell(200, null, line(PRODUCT, 1));
        orders.changeStatus(o.id(), "CANCELLED", null, EMPLOYEE);
        assertEquals(1000, points());
        orders.changeStatus(o.id(), "CANCELLED", null, EMPLOYEE);
        assertEquals(1000, points(), "hủy hai lần không trả điểm hai lần");
    }

    @Test
    void returnsGiveBackPointsInProportionAndCancelGivesTheRest() throws Exception {
        Order o = sell(300, null, line(OTHER_PRODUCT, 3));     // 405.000 − 30.000
        assertEquals(1000 - 300 + 37, points());
        o = orders.returnItems(o.id(), new ReturnRequest(List.of(line(OTHER_PRODUCT, 1)), "CASH", null, null), EMPLOYEE);
        assertMoney(125_000, o.refundedAmount());
        assertEquals(200, o.pointsStillUsed());
        assertEquals(1000 - 200 + 25, points());
        orders.changeStatus(o.id(), "CANCELLED", null, EMPLOYEE);
        assertEquals(1000, points());
    }

    @Test
    void returningEverythingPieceByPieceGivesBackEveryPoint() throws Exception {
        Order o = sell(310, null, line(PRODUCT, 1), line(OTHER_PRODUCT, 7));
        for (int i = 0; i < 7; i++) giveBack(o, line(OTHER_PRODUCT, 1));
        Order after = giveBack(o, line(PRODUCT, 1));
        assertEquals(1000, points());
        assertEquals(0, after.finalAmount().compareTo(after.refundedAmount()));
    }

    @Test
    void samePointsAreNotSpentTwiceAtOnce() throws Exception {
        execute("UPDATE customers SET loyalty_points = 100");
        var results = together(8, () -> sell(100, null, line(OTHER_PRODUCT, 1)));
        // Mỗi đơn chỉ tích được 12 điểm nên không đơn nào đủ 100 điểm để dùng lần nữa
        assertEquals(1, results.stream().filter(e -> e == null).count());
        assertEquals(12, points());
        assertEquals(19, stock(OTHER_PRODUCT));
        assertEquals(points() - 100, number("SELECT sum(change) FROM point_entries WHERE customer_id = 1"));
    }

    @Test
    void invalidPointsAreRefused() throws Exception {
        assertThrows(ApiException.class, () -> sell(1010, null, line(PRODUCT, 1)), "nhiều hơn số điểm đang có");
        assertThrows(ApiException.class, () -> sell(15, null, line(PRODUCT, 1)), "không chẵn nghìn");
        assertThrows(ApiException.class, () -> sell(-10, null, line(PRODUCT, 1)));
        execute("UPDATE customers SET loyalty_points = 9000");
        assertThrows(ApiException.class, () -> sell(4210, null, line(PRODUCT, 1)), "nhiều hơn tiền hàng");
        assertThrows(ApiException.class, () -> orders.checkout(new CheckoutRequest(null, List.of(line(PRODUCT, 1)), null, "CASH",
                null, null, null, null, null, 100), EMPLOYEE), "khách lẻ");
        assertEquals(9000, points());
        assertEquals(20, stock(PRODUCT));
        assertMoney(0, sell(4200, null, line(PRODUCT, 1)).finalAmount());
    }

    @Test
    void pointsNeverGoBelowZero() throws Exception {
        execute("UPDATE customers SET loyalty_points = 0");
        Order first = sell(0, null, line(PRODUCT, 3));         // tích 126 điểm
        sell(120, null, line(OTHER_PRODUCT, 1));               // tiêu 120, tích 12
        orders.changeStatus(first.id(), "CANCELLED", null, EMPLOYEE);
        assertEquals(0, points());
    }

    // ---------- Hạng ----------

    @Test
    void higherTierEarnsFasterAndReturnsUseTheSameRate() throws Exception {
        execute("UPDATE customers SET loyalty_points = 0");
        assertEquals("Thành viên", customers.get(CUSTOMER).tier());
        assertEquals(210, sell(0, null, line(PRODUCT, 5)).pointsEarned(), "lúc mua vẫn là hạng cũ");
        assertEquals("Bạc", customers.get(CUSTOMER).tier());
        assertMoney(2_100_000, customers.get(CUSTOMER).totalSpent());

        Order silver = sell(0, null, line(PRODUCT, 2));
        assertEquals(100, silver.pointsEarned(), "840.000 đ × 1,2");
        assertEquals(310, points());
        giveBack(silver, line(PRODUCT, 1));
        assertEquals(260, points());
        orders.changeStatus(silver.id(), "CANCELLED", null, EMPLOYEE);
        assertEquals(210, points());
    }

    @Test
    void onlineOrderEarnsByTierWhenDelivered() throws Exception {
        sell(0, null, line(PRODUCT, 5));
        int before = points();
        int id = online(phoneOf(CUSTOMER), null, line(PRODUCT, 1));
        assertEquals(before, points());
        assertEquals(50, orders.changeStatus(id, "PAID", null, EMPLOYEE).pointsEarned());
        assertEquals(before + 50, points());
        orders.changeStatus(id, "CANCELLED", null, EMPLOYEE);
        assertEquals(before, points());
    }

    // ---------- Mã khuyến mãi ----------

    @Test
    void voucherPointsAndManualDiscountAddUp() throws Exception {
        create("GIAM10", "PERCENT", 10, 50_000, 0, null, null);
        Order o = orders.checkout(new CheckoutRequest(CUSTOMER, List.of(line(PRODUCT, 1), line(OTHER_PRODUCT, 1)), new BigDecimal(5_000), "CASH",
                null, null, null, new BigDecimal(485_000), " giam10 ", 150), EMPLOYEE);
        assertEquals("GIAM10", o.voucherCode());
        assertMoney(50_000, o.voucherDiscount());      // 55.500 bị chặn ở mức tối đa
        assertMoney(15_000, o.pointsDiscount());
        assertMoney(5_000, o.manualDiscount());
        assertMoney(485_000, o.finalAmount());
    }

    @Test
    void percentRoundsDownToThousands() {
        Voucher v = voucher("X10", "PERCENT", 10, null, 100_000, null, null);
        assertMoney(13_000, v.discountFor(new BigDecimal(139_000)));
        assertMoney(0, v.discountFor(new BigDecimal(99_999)));
        assertMoney(30_000, voucher("X", "AMOUNT", 50_000, null, 0, null, null).discountFor(new BigDecimal(30_000)));
    }

    @Test
    void lastUseGoesToOneOrderAndCancelFreesIt() throws Exception {
        create("MOTLUOT", "AMOUNT", 20_000, null, 0, 1, null);
        List<Callable<?>> both = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String phone = "092200000" + i;
            both.add(() -> sell(0, "MOTLUOT", line(PRODUCT, 1)));
            both.add(() -> online(phone, "MOTLUOT", line(OTHER_PRODUCT, 1)));
        }
        assertEquals(1, together(both).stream().filter(e -> e == null).count());
        assertEquals(1, vouchers.list().getFirst().used());
        assertThrows(ApiException.class, () -> vouchers.check("MOTLUOT", null));

        orders.changeStatus(number("SELECT id FROM orders"), "CANCELLED", null, EMPLOYEE);
        assertEquals(0, vouchers.list().getFirst().used());
        assertNotNull(sell(0, "MOTLUOT", line(PRODUCT, 1)));
    }

    @Test
    void limitPerCustomerCoversCounterAndWeb() throws Exception {
        create("CHAO", "AMOUNT", 20_000, null, 0, null, 1);
        assertThrows(ApiException.class, () -> orders.checkout(new CheckoutRequest(null, List.of(line(PRODUCT, 1)), null, "CASH",
                null, null, null, null, "CHAO", null), EMPLOYEE), "khách lẻ");
        online(phoneOf(CUSTOMER), "CHAO", line(PRODUCT, 1));
        assertThrows(ApiException.class, () -> sell(0, "CHAO", line(PRODUCT, 1)));
        assertThrows(ApiException.class, () -> vouchers.check("CHAO", CUSTOMER));
        assertNotNull(vouchers.check("CHAO", OTHER_CUSTOMER));
    }

    @Test
    void datesMinimumAndPauseAreChecked() throws Exception {
        LocalDate today = LocalDate.now();
        Voucher v = create("THOIHAN", "AMOUNT", 20_000, null, 400_000, null, null);
        assertThrows(ApiException.class, () -> sell(0, "THOIHAN", line(OTHER_PRODUCT, 1)), "chưa đủ đơn tối thiểu");
        assertNotNull(sell(0, "THOIHAN", line(PRODUCT, 1)));
        for (var dates : List.of(new LocalDate[]{today.plusDays(1), null}, new LocalDate[]{null, today.minusDays(1)})) {
            vouchers.update(v.id(), with(v, dates[0], dates[1], true));
            assertThrows(ApiException.class, () -> sell(0, "THOIHAN", line(PRODUCT, 1)));
        }
        vouchers.update(v.id(), with(v, today, today, true));
        assertNotNull(sell(0, "THOIHAN", line(PRODUCT, 1)));
        vouchers.update(v.id(), with(v, null, null, false));
        assertThrows(ApiException.class, () -> sell(0, "THOIHAN", line(PRODUCT, 1)));
        vouchers.delete(v.id());
        assertEquals(404, assertThrows(ApiException.class, () -> vouchers.check("THOIHAN", null)).getStatus());
        create("THOIHAN", "AMOUNT", 10_000, null, 0, null, null);      // mã đã xóa thì tạo lại được
        assertThrows(ApiException.class, () -> create("thoihan", "AMOUNT", 10_000, null, 0, null, null));
    }

    @Test
    void invalidVouchersAreRefused() {
        assertThrows(ApiException.class, () -> create("Mèo", "AMOUNT", 1000, null, 0, null, null));
        assertThrows(ApiException.class, () -> create("QUA100", "PERCENT", 101, null, 0, null, null));
        assertThrows(ApiException.class, () -> create("AM", "AMOUNT", 1000, null, 0, null, null));
        assertThrows(ApiException.class, () -> create("KHONG", "AMOUNT", 0, null, 0, null, null));
        assertThrows(ApiException.class, () -> create("LUOT0", "AMOUNT", 1000, null, 0, 0, null));
    }

    @Test
    void webOrderUsesVoucherAndShowsIt() throws Exception {
        create("WEB20", "AMOUNT", 20_000, null, 0, 5, null);
        assertNull(shop.voucher("web20").maxUses(), "không lộ số lượt cho khách");
        var o = shop.placeOrder(order("0922000009", "WEB20", new BigDecimal(140_000), line(OTHER_PRODUCT, 1)), null);   // 135 − 20 + 25
        assertEquals("WEB20", o.voucherCode());
        assertMoney(20_000, o.discount());
        assertMoney(25_000, o.shippingFee());
        assertMoney(140_000, o.finalAmount());
        assertEquals(1, vouchers.list().getFirst().used());
        shop.cancel(o.trackingToken());
        assertEquals(0, vouchers.list().getFirst().used());
    }

    // ---------- Giá giảm ----------

    @Test
    void salePriceAppliesUntilItsLastDay() throws Exception {
        setSale(new BigDecimal(300_000), LocalDate.now());
        assertMoney(300_000, products.get(PRODUCT).sellingPrice());
        assertMoney(420_000, products.get(PRODUCT).price());
        assertMoney(300_000, sell(0, null, line(PRODUCT, 1)).finalAmount());
        var shown = shop.products().stream().filter(p -> p.id() == PRODUCT).findFirst().orElseThrow();
        assertMoney(300_000, shown.price());
        assertMoney(420_000, shown.originalPrice());

        execute("UPDATE products SET sale_ends_on = CURRENT_DATE - 1 WHERE id = 1");
        assertMoney(420_000, products.get(PRODUCT).sellingPrice());
        assertMoney(420_000, sell(0, null, line(PRODUCT, 1)).finalAmount());
        assertTrue(shop.products().stream().allMatch(p -> p.originalPrice() == null));
    }

    @Test
    void salePriceMustBeBelowPrice() {
        assertThrows(ApiException.class, () -> setSale(new BigDecimal(420_000), null));
        assertThrows(ApiException.class, () -> setSale(BigDecimal.ZERO, null));
        assertThrows(ApiException.class, () -> setSale(null, LocalDate.now()));
    }

    // ---------- Helper ----------

    private Order sell(int points, String voucher, CheckoutRequest.Line... lines) throws Exception {
        return orders.checkout(new CheckoutRequest(CUSTOMER, List.of(lines), null, "CASH", null, null, null, null, voucher, points), EMPLOYEE);
    }

    private Order giveBack(Order o, CheckoutRequest.Line line) throws Exception {
        return orders.returnItems(o.id(), new ReturnRequest(List.of(line), "CASH", null, null), EMPLOYEE);
    }

    private int online(String phone, String voucher, CheckoutRequest.Line line) throws Exception {
        return shop.placeOrder(order(phone, voucher, null, line), null).orderId();
    }

    private static ShopOrderRequest order(String phone, String voucher, BigDecimal expected, CheckoutRequest.Line line) {
        return new ShopOrderRequest("Khách", phone, "1 Đường A", null, "CASH", expected, List.of(line), null, voucher);
    }

    private Voucher create(String code, String kind, int value, Integer max, int minOrder, Integer uses, Integer perCustomer) throws Exception {
        return vouchers.create(voucher(code, kind, value, max, minOrder, uses, perCustomer));
    }

    private static Voucher voucher(String code, String kind, int value, Integer max, int minOrder, Integer uses, Integer perCustomer) {
        return new Voucher(null, code, "Thử", kind, new BigDecimal(value), max == null ? null : new BigDecimal(max), new BigDecimal(minOrder),
                null, null, uses, perCustomer, true, null);
    }

    private static Voucher with(Voucher v, LocalDate from, LocalDate to, boolean active) {
        return new Voucher(null, v.code(), v.name(), v.kind(), v.value(), v.maxDiscount(), v.minOrder(), from, to, v.maxUses(), v.maxUsesPerCustomer(), active, null);
    }

    private void setSale(BigDecimal price, LocalDate endsOn) throws Exception {
        Product p = products.get(PRODUCT);
        products.update(PRODUCT, new ProductRequest(p.categoryId(), p.name(), p.barcode(), p.price(), price, endsOn, null, null, p.unit(), null, null, p.version()));
    }

    /** Chạy cùng lúc, trả về lỗi của từng lượt (null là thành công). */
    private static List<Exception> together(int times, Callable<?> work) throws Exception {
        return together(java.util.Collections.nCopies(times, work));
    }

    private static List<Exception> together(List<? extends Callable<?>> work) throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(work.size())) {
            var futures = work.stream().map(w -> pool.submit(() -> {
                start.await();
                try {
                    w.call();
                    return (Exception) null;
                } catch (Exception e) {
                    return e;
                }
            })).toList();
            start.countDown();
            List<Exception> results = new ArrayList<>();
            for (var f : futures) results.add(f.get());
            results.stream().filter(e -> e != null && !(e instanceof ApiException)).findAny().ifPresent(e -> fail("lỗi ngoài dự kiến", e));
            return results;
        }
    }

    private static CheckoutRequest.Line line(int product, int quantity) { return new CheckoutRequest.Line(product, quantity); }

    private int points() throws Exception { return number("SELECT loyalty_points FROM customers WHERE id = " + CUSTOMER); }

    private String phoneOf(int customer) throws Exception { return customers.get(customer).phone(); }

    private static void assertMoney(int expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "mong đợi " + expected + ", nhận " + actual);
    }
}
