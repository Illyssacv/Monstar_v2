package com.monstaring.carrier;

import com.monstaring.carrier.CarrierEvent.Step;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CarrierStatusTest {

    private static CarrierEvent ghtk(int status, String reason, String time) {
        return GhtkTracker.event(status, reason, time).orElseThrow();
    }

    @Test
    void onlyConfirmedGhtkDeliveryIsSettled() {
        assertFalse(ghtk(45, null, null).settled(), "shipper báo tạm");
        assertTrue(ghtk(5, null, null).settled());
        assertTrue(ghtk(6, null, null).settled());
        assertEquals(ghtk(45, null, null).key("GHTK"), ghtk(5, null, null).key("GHTK"), "khách chỉ thấy một mốc đã giao");
    }

    @Test
    void internalAndUnknownGhtkCodesAreIgnored() {
        for (int status : new int[]{1, 11, 13, 0, 999}) assertTrue(GhtkTracker.event(status, null, null).isEmpty());
    }

    @Test
    void delaysOnDifferentDaysAreSeparateUpdates() {
        String monday = "2026-12-21T17:39:36+07:00", tuesday = "2026-12-22T09:00:00+07:00";
        assertEquals(ghtk(10, "x", monday).key("GHTK"), ghtk(410, "y", monday).key("GHTK"));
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
        assertTrue(TrackingMoreTracker.event("delivered", null).orElseThrow().settled());
        assertTrue(TrackingMoreTracker.event("exception", null).orElseThrow().step().needsAttention());
        for (String s : new String[]{"pending", "notfound", "inforeceived", "expired", ""}) {
            assertTrue(TrackingMoreTracker.event(s, null).isEmpty(), s);
        }
    }
}
