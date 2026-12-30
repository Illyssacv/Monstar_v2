package com.monstaring.service;

import com.monstaring.dto.BatchRequest;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.InventoryRequest;
import com.monstaring.dto.ProductRequest;
import com.monstaring.dto.ReceiptRequest;
import com.monstaring.dto.ReturnRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Batch;
import com.monstaring.model.Order;
import com.monstaring.model.ProfitReport;
import com.monstaring.model.Receipt;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

/** Lô hàng, hạn sử dụng, phiếu nhập và lãi gộp. Giá bán trong test: sản phẩm 1 = 100.000 đ, sản phẩm 2 = 50.000 đ. */
class InventoryTest extends DatabaseTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired OrderService orders;
    @Autowired ShopService shop;
    @Autowired InventoryService inventory;
    @Autowired ProductService products;
    @Autowired ReportService reports;

    @BeforeEach
    void emptyStock() throws Exception {
        setStock(0);
        execute("UPDATE products SET sale_price = NULL, sale_ends_on = NULL, low_stock_at = 10, price = CASE id WHEN 1 THEN 100000 ELSE 50000 END WHERE id IN (1, 2)");
    }

    /** Điều kiện của epic, đúng sau mọi test. */
    @AfterEach
    void batchesAlwaysAddUpToStock() throws Exception {
        assertEquals(0, number("""
                SELECT count(*) FROM products p
                WHERE stock_quantity <> (SELECT COALESCE(sum(remaining), 0) FROM stock_batches b WHERE b.product_id = p.id)"""));
    }

    // ---------- Xuất theo hạn dùng ----------

    @Test
    void nearestExpiryIsSoldFirst() throws Exception {
        receive(line(PRODUCT, 5, 60_000, null), line(PRODUCT, 5, 70_000, TODAY.plusDays(90)), line(PRODUCT, 5, 80_000, TODAY.plusDays(10)));
        sell(PRODUCT, 7);
        assertEquals(Map.of(80_000, 0, 70_000, 3, 60_000, 5), remainingByCost());
        assertEquals(8, stock(PRODUCT));
    }

    @Test
    void expiredStockIsNotSold() throws Exception {
        receive(line(PRODUCT, 4, 60_000, TODAY), line(PRODUCT, 3, 70_000, TODAY.plusDays(5)));
        execute("UPDATE stock_batches SET expires_on = CURRENT_DATE - 1 WHERE unit_cost = 70000");
        assertEquals(7, products.get(PRODUCT).stockQuantity());
        assertEquals(4, products.get(PRODUCT).sellableQuantity(), "hạn hôm nay vẫn bán được");
        assertEquals(4, shop.products().stream().filter(p -> p.id() == PRODUCT).findFirst().orElseThrow().available());

        assertEquals(409, assertThrows(ApiException.class, () -> sell(PRODUCT, 5)).getStatus());
        assertEquals(7, stock(PRODUCT), "bán không được thì không trừ kho");
        sell(PRODUCT, 4);

        Batch expired = inventory.expiring(30).getFirst();
        assertEquals(3, expired.remaining());
        inventory.adjust(new InventoryRequest(PRODUCT, "EXPORT", 3, "Hết hạn", expired.id(), null, null), EMPLOYEE);
        assertEquals(0, stock(PRODUCT));
        assertTrue(inventory.expiring(30).isEmpty());
    }

    @Test
    void cancelAndReturnPutGoodsBackIntoTheirBatches() throws Exception {
        receive(line(PRODUCT, 2, 60_000, TODAY.plusDays(10)), line(PRODUCT, 5, 70_000, TODAY.plusDays(90)));
        Order o = sell(PRODUCT, 4);
        assertEquals(Map.of(60_000, 0, 70_000, 3), remainingByCost());
        giveBack(o, PRODUCT, 3);
        assertEquals(Map.of(60_000, 1, 70_000, 5), remainingByCost());
        orders.changeStatus(o.id(), "CANCELLED", null, EMPLOYEE);
        assertEquals(Map.of(60_000, 2, 70_000, 5), remainingByCost());
        assertEquals(7, stock(PRODUCT));
    }

    @Test
    void cancellingAnInvoiceFromBeforeBatchesStillRestocks() throws Exception {
        receive(line(PRODUCT, 5, 60_000, null));
        Order o = sell(PRODUCT, 2);
        execute("DELETE FROM order_batches");       // hóa đơn có từ trước khi nâng cấp
        orders.changeStatus(o.id(), "CANCELLED", null, EMPLOYEE);
        assertEquals(5, stock(PRODUCT));
    }

    @Test
    void manySellersNeverOversellOrBreakBatches() throws Exception {
        receive(line(PRODUCT, 3, 60_000, TODAY.plusDays(3)), line(PRODUCT, 4, 70_000, TODAY.plusDays(9)), line(PRODUCT, 3, 80_000, null),
                line(OTHER_PRODUCT, 10, 30_000, null));
        List<Callable<?>> work = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String phone = "093300000" + i;
            work.add(() -> sell(PRODUCT, 1));
            work.add(() -> shop.placeOrder(new ShopOrderRequest("Khách", phone, "Hà Nội", null, "CASH", null,
                    List.of(new CheckoutRequest.Line(OTHER_PRODUCT, 1), new CheckoutRequest.Line(PRODUCT, 1)), null, null), null));
        }
        work.add(() -> receive(line(OTHER_PRODUCT, 1, 30_000, null), line(PRODUCT, 1, 90_000, TODAY.plusDays(1))));
        var errors = together(work);
        int sold = number("SELECT COALESCE(sum(quantity), 0) FROM order_batches WHERE product_id = 1");
        assertEquals(11, sold + stock(PRODUCT));
        assertEquals(16 - errors.stream().filter(e -> e != null).count(), sold);
        assertTrue(sold >= 10, "đã bán " + sold);
    }

    // ---------- Phiếu nhập ----------

    @Test
    void receiptAddsStockAndCanBeCancelledWhileUntouched() throws Exception {
        Receipt r = receive(line(PRODUCT, 5, 60_000, null), line(OTHER_PRODUCT, 2, 30_000, null));
        assertEquals("PN%06d".formatted(r.id()), r.code());
        assertMoney(360_000, r.totalCost());
        assertEquals(2, r.items().size());
        assertEquals(2, count("inventory_transactions"));

        Order o = sell(PRODUCT, 1);
        assertEquals(409, assertThrows(ApiException.class, () -> inventory.cancelReceipt(r.id(), EMPLOYEE)).getStatus());
        assertEquals(2, stock(OTHER_PRODUCT));
        orders.changeStatus(o.id(), "CANCELLED", null, EMPLOYEE);

        assertNotNull(inventory.cancelReceipt(r.id(), EMPLOYEE).cancelledAt());
        assertEquals(0, stock(PRODUCT));
        assertEquals(0, stock(OTHER_PRODUCT));
        assertThrows(ApiException.class, () -> inventory.cancelReceipt(r.id(), EMPLOYEE));
    }

    @Test
    void resentReceiptCountsOnce() throws Exception {
        var request = new ReceiptRequest(null, List.of(line(PRODUCT, 5, 60_000, null)), null, "gui-lai");
        together(java.util.Collections.nCopies(5, () -> inventory.createReceipt(request, EMPLOYEE)));
        assertEquals(5, stock(PRODUCT));
        assertEquals(1, count("stock_receipts"));
    }

    @Test
    void badReceiptChangesNothing() throws Exception {
        assertThrows(ApiException.class, this::receive);
        assertThrows(ApiException.class, () -> receive(line(PRODUCT, 1, 60_000, null), line(PRODUCT, 0, 60_000, null)));
        assertThrows(ApiException.class, () -> receive(line(PRODUCT, 1, -1, null)));
        assertThrows(ApiException.class, () -> receive(line(PRODUCT, 1, 60_000, TODAY.minusDays(1))), "hàng đã hết hạn");
        assertThrows(ApiException.class, () -> receive(line(PRODUCT, 1, 60_000, null), line(999_999, 1, 60_000, null)));
        assertThrows(ApiException.class, () -> inventory.createReceipt(new ReceiptRequest(999, List.of(line(PRODUCT, 1, 1, null)), null, null), EMPLOYEE));
        assertEquals(0, stock(PRODUCT));
        assertEquals(0, count("stock_receipts"));
    }

    // ---------- Xuất, kiểm kê ----------

    @Test
    void adjustmentsKeepBatchesInStep() throws Exception {
        receive(line(PRODUCT, 5, 60_000, TODAY.plusDays(10)), line(PRODUCT, 5, 70_000, null));
        adjust("EXPORT", 6);
        assertEquals(Map.of(60_000, 0, 70_000, 4), remainingByCost());
        adjust("ADJUST", 3);
        assertEquals(Map.of(60_000, 0, 70_000, 7), remainingByCost());
        adjust("ADJUST", -7);
        adjust("ADJUST", 2);        // kho trống thì thành một lô mới
        assertEquals(2, stock(PRODUCT));

        receive(line(OTHER_PRODUCT, 3, 30_000, null));
        int other = inventory.batches(OTHER_PRODUCT).getFirst().id();
        assertThrows(ApiException.class, () -> inventory.adjust(new InventoryRequest(PRODUCT, "EXPORT", 1, null, other, null, null), EMPLOYEE), "lô của sản phẩm khác");
        assertThrows(ApiException.class, () -> inventory.adjust(new InventoryRequest(OTHER_PRODUCT, "EXPORT", 4, null, other, null, null), EMPLOYEE));
        assertThrows(ApiException.class, () -> adjust("EXPORT", 3));
    }

    @Test
    void newProductStartsWithABatch() throws Exception {
        var p = products.create(new ProductRequest(1, "Món mới " + System.nanoTime(), null, new BigDecimal(1000), null, null, 8, 3, "cái", null, null, null), EMPLOYEE);
        assertEquals(8, p.stockQuantity());
        assertEquals(3, p.lowStockAt());
        assertEquals(8, inventory.batches(p.id()).getFirst().remaining());
        execute("UPDATE products SET deleted = TRUE WHERE id = " + p.id());
    }

    @Test
    void databaseRefusesStockWithoutBatches() {
        assertThrows(SQLException.class, () -> execute("UPDATE products SET stock_quantity = 5 WHERE id = 1"));
        assertThrows(SQLException.class, () -> execute("INSERT INTO stock_batches (product_id, quantity, remaining) VALUES (1, 1, 1)"));
    }

    @Test
    void lowStockUsesEachProductsOwnLevel() throws Exception {
        receive(line(PRODUCT, 6, 60_000, null), line(OTHER_PRODUCT, 6, 30_000, null));
        execute("UPDATE products SET low_stock_at = 5 WHERE id = 1");
        var low = products.lowStock().stream().map(p -> p.id()).toList();
        assertFalse(low.contains(PRODUCT));
        assertTrue(low.contains(OTHER_PRODUCT));
        sell(PRODUCT, 1);
        assertTrue(products.lowStock().stream().anyMatch(p -> p.id() == PRODUCT));
    }

    // ---------- Lãi gộp ----------

    @Test
    void profitUsesTheCostAtTheTimeOfSale() throws Exception {
        receive(line(PRODUCT, 2, 60_000, TODAY.plusDays(10)), line(PRODUCT, 5, 70_000, null));
        sell(PRODUCT, 3);           // 300.000 − (60 + 60 + 70)
        assertTotals(3, 300_000, 190_000, 110_000, 0, profit().summary());

        Batch b = inventory.batches(PRODUCT).getFirst();
        inventory.updateBatch(b.id(), new BatchRequest("L1", null, new BigDecimal(90_000)));
        assertTotals(3, 300_000, 190_000, 110_000, 0, profit().summary());
        sell(PRODUCT, 1);
        assertTotals(4, 400_000, 280_000, 120_000, 0, profit().summary());
    }

    @Test
    void discountsAndReturnsLowerProfitAndEveryViewAgrees() throws Exception {
        receive(line(PRODUCT, 5, 60_000, null), line(OTHER_PRODUCT, 5, 30_000, null));
        Order o = orders.checkout(new CheckoutRequest(null, List.of(new CheckoutRequest.Line(PRODUCT, 2), new CheckoutRequest.Line(OTHER_PRODUCT, 2)),
                new BigDecimal(30_000), "CASH", null, null, null, null, null, null), EMPLOYEE);      // 300.000 − 30.000
        assertTotals(4, 270_000, 180_000, 90_000, 0, profit().summary());
        giveBack(o, PRODUCT, 1);    // hoàn 90.000
        ProfitReport r = profit();
        assertTotals(3, 180_000, 120_000, 60_000, 0, r.summary());
        assertTotals(3, 180_000, 120_000, 60_000, 0, r.byDay().getFirst().totals());
        assertTotals(1, 90_000, 60_000, 30_000, 0, r.byProduct().get(0).totals());
        assertTotals(2, 90_000, 60_000, 30_000, 0, r.byProduct().get(1).totals());
        orders.changeStatus(o.id(), "CANCELLED", null, EMPLOYEE);
        assertTotals(0, 0, 0, 0, 0, profit().summary());
    }

    @Test
    void goodsWithoutCostAreCountedButNotAsProfit() throws Exception {
        setStock(1);                // hàng có từ trước, không rõ giá nhập
        receive(line(PRODUCT, 5, 60_000, null));
        sell(PRODUCT, 3);           // 1 món không rõ giá, 2 món lãi 40.000
        assertTotals(3, 300_000, 120_000, 80_000, 1, profit().summary());
    }

    @Test
    void excelHasTheSameNumbers() throws Exception {
        receive(line(PRODUCT, 5, 61_234, null));
        sell(PRODUCT, 1);
        Map<String, String> files = new HashMap<>();
        Path file = Files.createTempFile("bao-cao", ".xlsx");
        try {
            Files.write(file, reports.excel(TODAY, TODAY));
            try (var zip = new ZipFile(file.toFile())) {
                for (var e : java.util.Collections.list(zip.entries())) files.put(e.getName(), new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8));
            }
        } finally {
            Files.delete(file);
        }
        for (int sheet = 1; sheet <= 3; sheet++) {
            String xml = files.get("xl/worksheets/sheet" + sheet + ".xml");
            assertTrue(xml.contains("<v>61234</v>") && xml.contains("<v>38766</v>"), "trang " + sheet);
        }
        assertEquals(4, files.get("xl/workbook.xml").split("<sheet ").length, "ba trang: tổng quan, theo ngày, theo sản phẩm");
    }

    // ---------- Helper ----------

    private Receipt receive(ReceiptRequest.Line... lines) throws Exception {
        return inventory.createReceipt(new ReceiptRequest(null, List.of(lines), null, null), EMPLOYEE);
    }

    private static ReceiptRequest.Line line(int product, int quantity, int cost, LocalDate expiresOn) {
        return new ReceiptRequest.Line(product, quantity, new BigDecimal(cost), expiresOn, null);
    }

    private void adjust(String type, int quantity) throws Exception {
        inventory.adjust(new InventoryRequest(PRODUCT, type, quantity, null, null, null, null), EMPLOYEE);
    }

    private Order sell(int product, int quantity) throws Exception {
        return orders.checkout(new CheckoutRequest(null, List.of(new CheckoutRequest.Line(product, quantity)), null, "CASH", null, null, null, null, null, null), EMPLOYEE);
    }

    private void giveBack(Order o, int product, int quantity) throws Exception {
        orders.returnItems(o.id(), new ReturnRequest(List.of(new CheckoutRequest.Line(product, quantity)), "CASH", null, null), EMPLOYEE);
    }

    private ProfitReport profit() throws Exception { return reports.profit(TODAY, TODAY); }

    private Map<Integer, Integer> remainingByCost() throws Exception {
        return db.run(c -> {
            Map<Integer, Integer> m = new HashMap<>();
            var rs = c.createStatement().executeQuery("SELECT unit_cost, sum(remaining) FROM stock_batches WHERE product_id = 1 GROUP BY unit_cost");
            while (rs.next()) m.put(rs.getInt(1), rs.getInt(2));
            return m;
        });
    }

    /** Chạy cùng lúc, trả về lỗi của từng việc (null là thành công). */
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

    private static void assertTotals(int quantity, int revenue, int cost, int profit, int unknown, ProfitReport.Totals t) {
        assertEquals(List.of(quantity, revenue, cost, profit, unknown),
                List.of(t.quantity(), t.revenue().intValue(), t.cost().intValue(), t.profit().intValue(), t.unknownQuantity()));
    }

    private static void assertMoney(int expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "cần " + expected + ", nhận " + actual);
    }
}
