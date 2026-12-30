package com.monstaring.service;

import com.monstaring.carrier.CarrierEvent;
import com.monstaring.carrier.CarrierEvent.Step;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.PackingOrder;
import com.monstaring.model.Shipment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

/** Màn hình đóng gói. Nhân viên mẫu #4 thuộc bộ phận đóng gói và giao hàng. */
class PackingTest extends DatabaseTest {

    private static final int CASHIER = 3, PACKER = 4;
    private static int phone = 977000100;

    @Autowired ShopService shop;
    @Autowired OrderService orders;
    @Autowired PackingService packing;
    @Autowired CarrierSync carriers;

    @BeforeEach
    void clean() throws Exception {
        for (PackingOrder o : packing.list()) orders.changeStatus(o.orderId(), "CANCELLED", null, CASHIER);
        execute("DELETE FROM inbox_messages");
    }

    @Test
    void onlyConfirmedOrdersWithoutCustomerData() throws Exception {
        OnlineOrder o = place();
        assertEquals(List.of(), packing.list(), "chưa xác nhận thì chưa hiện");
        confirm(o);
        PackingOrder p = packing.list().getFirst();
        assertEquals(o.code(), p.code());
        assertNotNull(p.confirmedAt());
        assertNull(p.packedAt());
        assertEquals(List.of(2, 1), p.items().stream().map(PackingOrder.Item::quantity).toList());
        String all = packing.list().toString();       // record in ra mọi trường
        for (String secret : List.of("Bí Mật", o.phone(), "Phố Vắng", "Giao sau 18h")) assertFalse(all.contains(secret), secret);
    }

    @Test
    void packAndUnpack() throws Exception {
        OnlineOrder first = confirm(place()), second = confirm(place());
        packing.setPacked(first.orderId(), true, PACKER);
        assertEquals(0, messages("gói xong"), "không báo lại cho chính người gói");
        packing.setPacked(first.orderId(), false, CASHIER);
        packing.setPacked(first.orderId(), true, CASHIER);
        packing.setPacked(first.orderId(), true, PACKER);        // người sau bấm trùng thì giữ người gói đầu
        List<PackingOrder> list = packing.list();
        assertEquals(List.of(second.orderId(), first.orderId()), list.stream().map(PackingOrder::orderId).toList(), "đơn chưa gói lên trước");
        assertEquals(CASHIER, number("SELECT packed_by FROM online_orders WHERE order_id = " + first.orderId()));
        assertEquals(1, messages("gói xong"));
        assertNotNull(shop.get(first.orderId()).packedAt());
        assertNull(shop.track(first.trackingToken()).packedAt(), "khách không thấy");

        packing.setPacked(first.orderId(), false, PACKER);
        packing.setPacked(first.orderId(), false, PACKER);
        assertNull(packing.list().getFirst().packedAt());
        assertEquals(1, messages("gói lại"), "chỉ lần do người khác bấm");
    }

    @Test
    void finishedOrdersCannotBePacked() throws Exception {
        OnlineOrder pending = place();
        assertEquals(409, status(() -> packing.setPacked(pending.orderId(), true, PACKER)));
        orders.changeStatus(pending.orderId(), "CANCELLED", null, CASHIER);
        assertEquals(409, status(() -> packing.setPacked(pending.orderId(), true, PACKER)));
        assertEquals(404, status(() -> packing.setPacked(1, true, PACKER)), "hóa đơn tại quầy không phải đơn online");
        assertEquals(404, status(() -> packing.setPacked(999_999, true, PACKER)));

        OnlineOrder shipped = confirm(place());
        orders.changeStatus(shipped.orderId(), "SHIPPING", null, CASHIER);
        assertEquals(409, status(() -> packing.setPacked(shipped.orderId(), true, PACKER)));
        assertEquals(List.of(), packing.list());
    }

    @Test
    void cancellingAPackedOrderTellsEachPersonOnce() throws Exception {
        OnlineOrder o = confirm(place());
        packing.setPacked(o.orderId(), true, PACKER);
        orders.changeStatus(o.orderId(), "CANCELLED", null, CASHIER);
        assertEquals(1, messages("không giao nữa"));
        assertEquals(List.of(), packing.list());

        OnlineOrder shipping = confirm(place());
        orders.changeStatus(shipping.orderId(), "SHIPPING", null, CASHIER);
        orders.changeStatus(shipping.orderId(), "CANCELLED", null, CASHIER);
        assertEquals(2, messages("không giao nữa"), "đang giao mà hủy thì người giao phải biết");
    }

    @Test
    void packingAndCancellingAtOnceStaysConsistent() throws Exception {
        for (int round = 0; round < 5; round++) {
            execute("DELETE FROM inbox_messages");
            OnlineOrder o = confirm(place());
            List<Callable<Void>> work = new ArrayList<>();
            for (int i = 0; i < 4; i++) work.add(() -> { packing.setPacked(o.orderId(), true, CASHIER); return null; });
            work.add(() -> { orders.changeStatus(o.orderId(), "CANCELLED", null, CASHIER); return null; });
            try (var pool = Executors.newFixedThreadPool(5)) {
                for (var f : pool.invokeAll(work)) {
                    try { f.get(); } catch (ExecutionException e) { assertInstanceOf(ApiException.class, e.getCause()); }
                }
            }
            assertEquals("CANCELLED", shop.get(o.orderId()).status());
            assertTrue(messages("gói xong") <= 1);
            assertEquals(messages("gói xong"), messages("không giao nữa"), "đã báo giao thì phải báo hủy");
        }
    }

    /** Tin của hãng vừa sửa online_orders vừa đổi trạng thái, đóng gói cũng vậy: khác thứ tự khóa là kẹt nhau. */
    @Test
    void packingAndCarrierNewsAtOnceDoNotDeadlock() throws Exception {
        for (int round = 0; round < 25; round++) {
            OnlineOrder o = confirm(place());
            String label = "S1.PACK." + round;
            shop.updateShipment(o.orderId(), new Shipment("GHTK", null, label, null));
            List<Callable<Void>> work = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                boolean packed = i % 2 == 0;
                work.add(() -> { packing.setPacked(o.orderId(), packed, PACKER); return null; });
            }
            work.add(() -> { carriers.receiveGhtk(label, null, new CarrierEvent(Step.PICKED_UP, null, "tin " + label, true, null)); return null; });
            try (var pool = Executors.newFixedThreadPool(5)) {
                for (var f : pool.invokeAll(work)) {
                    try { f.get(); } catch (ExecutionException e) { assertInstanceOf(ApiException.class, e.getCause(), () -> String.valueOf(e.getCause())); }
                }
            }
            assertEquals("SHIPPING", shop.get(o.orderId()).status());
            orders.changeStatus(o.orderId(), "CANCELLED", null, CASHIER);      // trả hàng mẫu về kho cho vòng sau
        }
    }

    private interface Work { void run() throws Exception; }

    private static int status(Work w) { return assertThrows(ApiException.class, w::run).getStatus(); }

    private int messages(String text) throws Exception { return number("SELECT count(*) FROM inbox_messages WHERE title LIKE '%" + text + "%'"); }

    private OnlineOrder place() throws Exception {
        return shop.placeOrder(new ShopOrderRequest("Khách Bí Mật", "0" + phone++, "1 Phố Vắng", "Giao sau 18h", "CASH", null,
                List.of(new CheckoutRequest.Line(PRODUCT, 2), new CheckoutRequest.Line(OTHER_PRODUCT, 1)), null, null), null);
    }

    private OnlineOrder confirm(OnlineOrder o) throws Exception {
        orders.changeStatus(o.orderId(), "CONFIRMED", null, CASHIER);
        return o;
    }
}
