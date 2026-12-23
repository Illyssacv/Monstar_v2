package com.monstaring.carrier;

import com.monstaring.carrier.CarrierEvent.Step;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CarrierStatusTest {

    private static CarrierEvent ghtk(int status, String reason, String time) {
        return GhtkTracker.event(status, reason, time, null, false).orElseThrow();
    }

    @Test
    void shipperReportsAreInformationalOnly() {
        for (int status : new int[]{123, 127, 128, 45, 49, 410}) assertFalse(ghtk(status, null, null).official(), "mã " + status);
        for (int status : new int[]{-1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 20, 21}) assertTrue(ghtk(status, null, null).official(), "mã " + status);
        assertEquals("GHTK: shipper báo đã giao hàng", ghtk(45, null, null).message("GHTK"));
        assertNotEquals(ghtk(45, null, null).key("GHTK"), ghtk(5, null, null).key("GHTK"));
        assertEquals(ghtk(5, null, null).key("GHTK"), ghtk(6, null, null).key("GHTK"), "đã đối soát không phải mốc mới với khách");
    }

    @Test
    void partialDeliveryIsNotADelivery() {
        var event = GhtkTracker.event(5, null, null, 50_000L, true).orElseThrow();
        assertEquals(Step.PARTIALLY_DELIVERED, event.step());
        assertTrue(event.step().needsAttention());
    }

    @Test
    void internalAndUnknownGhtkCodesAreIgnored() {
        for (int status : new int[]{1, 11, 13, 0, 999}) assertTrue(GhtkTracker.event(status, null, null, null, false).isEmpty());
    }

    @Test
    void delaysOnDifferentDaysAreSeparateUpdates() {
        String monday = "2026-12-21T17:39:36+07:00", tuesday = "2026-12-22T09:00:00+07:00";
        assertEquals(ghtk(10, "x", monday).key("GHTK"), ghtk(10, "y", monday).key("GHTK"));
        assertNotEquals(ghtk(10, "x", monday).key("GHTK"), ghtk(10, "x", tuesday).key("GHTK"));
        assertEquals(ghtk(3, null, monday).key("GHTK"), ghtk(3, null, tuesday).key("GHTK"));
    }

    @Test
    void messageIncludesReasonAndFitsTheColumn() {
        assertEquals("GHTK hẹn giao lại: Không gọi được cho người nhận",
                ghtk(10, " Không gọi được cho người nhận ", null).message("GHTK"));
        assertEquals("GHTK đã lấy hàng", ghtk(3, "", null).message("GHTK"));
        assertEquals(200, ghtk(9, "x".repeat(500), null).message("GHTK").length());
    }

    @Test
    void mapsTrackingMoreStatuses() {
        assertEquals(Step.DELIVERING, TrackingMoreTracker.event("pickup", null).orElseThrow().step());
        assertEquals(Step.IN_TRANSIT, TrackingMoreTracker.event("transit", null).orElseThrow().step());
        assertEquals(Step.DELIVERED, TrackingMoreTracker.event("delivered", null).orElseThrow().step());
        assertTrue(TrackingMoreTracker.event("exception", null).orElseThrow().step().needsAttention());
        for (String s : new String[]{"pending", "notfound", "inforeceived", "expired", ""}) {
            assertTrue(TrackingMoreTracker.event(s, null).isEmpty(), s);
        }
    }
}
