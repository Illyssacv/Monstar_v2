package com.example.demofx.api;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class FormatUtilTest {

    @Test
    void parsesVndWithAnyThousandSeparator() {
        for (String s : new String[]{"50000", "50.000", "50,000", "50 000", "  50.000 "}) {
            assertEquals(new BigDecimal(50_000), FormatUtil.parseMoney(s), s);
        }
        assertEquals(new BigDecimal(1_250_000), FormatUtil.parseMoney("1.250.000"));
        assertEquals(BigDecimal.ZERO, FormatUtil.parseMoney("0"));
    }

    @Test
    void rejectsAmbiguousText() {
        for (String s : new String[]{null, "", "abc", "-5", "50.5", "50.00", "1.250,000", "1250.000", "50k"}) {
            assertNull(FormatUtil.parseMoney(s), String.valueOf(s));
        }
    }
}
