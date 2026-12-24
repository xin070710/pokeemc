package com.pokeemc.trade.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeScreenLayoutTest {

    @Test
    void countdownAndFeeSitAboveActionButtons() {
        assertTrue(TradeScreenLayout.statusRowClearOfButtons());
        assertTrue(TradeScreenLayout.feeColumnInsidePanel());
        assertTrue(TradeScreenLayout.BUTTON_Y + TradeScreenLayout.BUTTON_H <= TradeScreenLayout.HEIGHT);
    }
}
