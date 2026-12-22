package com.monstaring.presentation.swing;

import com.monstaring.domain.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UiMoneyTest {

    @Test
    void readsVndWithOrWithoutThousandsSeparators() {
        for (String s : new String[]{"20000", "20.000", "20,000", "20 000", " 20.000 "}) {
            assertEquals(new BigDecimal("20000"), Ui.parseMoney(s), s);
        }
        assertEquals(new BigDecimal("1250000"), Ui.parseMoney("1.250.000"));
        assertEquals(BigDecimal.ZERO, Ui.parseMoney("0"));
    }

    @Test
    void rejectsAmbiguousOrInvalidInput() {
        for (String s : new String[]{"", "12.5", "20.00", "2000.000", "-5000", "10k", "abc"}) {
            assertThrows(BusinessException.class, () -> Ui.parseMoney(s), s);
        }
    }
}
