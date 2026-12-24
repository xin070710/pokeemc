package com.pokeemc.emc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmcMathTest {

    @Test
    void multiplyExactComputesStackValue() {
        assertEquals(8192L * 64, EmcMath.multiplyExact(8192L, 64));
    }

    @Test
    void multiplyExactRejectsOverflow() {
        assertThrows(ArithmeticException.class, () -> EmcMath.multiplyExact(Long.MAX_VALUE, 2));
    }

    @Test
    void multiplySaturatingCapsAtMax() {
        assertEquals(Long.MAX_VALUE, EmcMath.multiplySaturating(Long.MAX_VALUE, 2));
    }

    @Test
    void addExactRejectsOverflow() {
        assertThrows(ArithmeticException.class, () -> EmcMath.addExact(Long.MAX_VALUE, 1));
    }

    @Test
    void sellMustNotExceedBuy() {
        assertTrue(EmcMath.sellNotAboveBuy(2000L, 650L));
        assertTrue(EmcMath.sellNotAboveBuy(0L, 100L));
        assertFalse(EmcMath.sellNotAboveBuy(100L, 101L));
        assertFalse(EmcMath.sellNotAboveBuy(-1L, 0L));
    }
}
