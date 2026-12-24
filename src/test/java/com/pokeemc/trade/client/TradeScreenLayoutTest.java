package com.pokeemc.trade.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeScreenLayoutTest {

    @Test
    void countdownAndFeeSitAboveActionButtons() {
        assertTrue(TradeScreenLayout.statusRowClearOfButtons());
        assertTrue(TradeScreenLayout.actionButtonsDoNotOverlap());
        assertTrue(TradeScreenLayout.labelsFitButtons());
        assertTrue(TradeScreenLayout.statusLinesFitPanel());
        assertTrue(TradeScreenLayout.BUTTON_Y + TradeScreenLayout.BUTTON_H <= TradeScreenLayout.HEIGHT);
    }

    @Test
    void confirmCancelAndClaimHitBoxesMatchButtons() {
        assertTrue(TradeScreenLayout.hitsConfirm(TradeScreenLayout.CONFIRM_X + 2, TradeScreenLayout.BUTTON_Y + 2));
        assertTrue(TradeScreenLayout.hitsCancel(TradeScreenLayout.CANCEL_X + 2, TradeScreenLayout.BUTTON_Y + 2));
        assertTrue(TradeScreenLayout.hitsClaim(TradeScreenLayout.CLAIM_X + 2, TradeScreenLayout.BUTTON_Y + 2));
        assertFalse(TradeScreenLayout.hitsConfirm(TradeScreenLayout.CANCEL_X + 2, TradeScreenLayout.BUTTON_Y + 2));
        assertFalse(TradeScreenLayout.hitsCancel(TradeScreenLayout.CONFIRM_X + 2, TradeScreenLayout.BUTTON_Y + 2));
        assertFalse(TradeScreenLayout.hitsClaim(10, 10));
    }
}
