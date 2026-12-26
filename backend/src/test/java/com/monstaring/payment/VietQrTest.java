package com.monstaring.payment;

import com.monstaring.http.ApiException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class VietQrTest {

    /** Chuỗi mong đợi do thư viện độc lập vietnam-qr-pay (npm, bản 1.6.0) tạo ra, không phải chép từ code này. */
    @Test
    void matchesReferenceLibrary() {
        assertEquals("00020101021238540010A00000072701240006970436011001234567890208QRIBFTTA530370454064860005802VN62210817HD2612261015001236304897A",
                new VietQr("Vietcombank", "0123456789", "").payload("HD261226101500123", new BigDecimal("486000")));
        assertEquals("00020101021238560010A000000727012600069704220112VQRQ0001abcd0208QRIBFTTA5303704540410005802VN62210817HD26122610150012463042586",
                new VietQr("970422", "VQRQ0001abcd", "").payload("HD261226101500124", new BigDecimal("1000")));
    }

    @Test
    void acceptsBankNamesAsPeopleWriteThem() {
        assertTrue(new VietQr(" mb bank ", "0123 456 789", "").enabled());
    }

    @Test
    void refusesToStartWithWrongAccount() {
        assertFalse(new VietQr("", "", "").enabled());
        assertThrows(IllegalStateException.class, () -> new VietQr("Ngân hàng lạ", "0123456789", ""));
        assertThrows(IllegalStateException.class, () -> new VietQr("Vietcombank", "", ""));
        assertThrows(IllegalStateException.class, () -> new VietQr("", "0123456789", ""));
    }

    @Test
    void rejectsAmountsThatCannotBeTransferred() {
        var qr = new VietQr("Vietcombank", "0123456789", "");
        for (String amount : new String[]{"0", "-5", "0.5", "1e20"}) {
            assertEquals(400, assertThrows(ApiException.class, () -> qr.create("HD1", new BigDecimal(amount)), amount).getStatus());
        }
        assertTrue(qr.create("HD1", new BigDecimal("45000.00")).image().length > 100);
    }
}
