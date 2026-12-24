package com.pokeemc.trade.client;

import com.pokeemc.trade.model.DeliveryPreference;
import com.pokeemc.trade.model.TradeCapability;
import com.pokeemc.trade.model.TradeStatus;
import com.pokeemc.trade.network.TradeSnapshotPacket;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeScreenModelTest {

    @Test
    void confirmAndCancelFollowTradeStatus() {
        assertFalse(TradeScreenModel.confirmEnabled(null));
        assertTrue(TradeScreenModel.confirmEnabled(snapshot(TradeStatus.OPEN, 0L)));
        assertTrue(TradeScreenModel.confirmEnabled(snapshot(TradeStatus.LOCKED, 4_000L)));
        assertFalse(TradeScreenModel.confirmEnabled(snapshot(TradeStatus.INVITED, 0L)));
        assertTrue(TradeScreenModel.cancelEnabled(snapshot(TradeStatus.OPEN, 0L)));
        assertTrue(TradeScreenModel.cancelEnabled(snapshot(TradeStatus.LOCKED, 4_000L)));
        assertFalse(TradeScreenModel.cancelEnabled(null));
    }

    @Test
    void lockCountdownRoundsUpToWholeSeconds() {
        TradeSnapshotPacket locked = snapshot(TradeStatus.LOCKED, 4_000L);
        assertEquals(3L, TradeScreenModel.lockSecondsLeft(locked, 1_001L));
        assertEquals(0L, TradeScreenModel.lockSecondsLeft(locked, 4_000L));
        assertEquals(0L, TradeScreenModel.lockSecondsLeft(snapshot(TradeStatus.OPEN, 0L), 1_000L));
    }

    private static TradeSnapshotPacket snapshot(TradeStatus status, long lockDeadline) {
        UUID self = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID other = UUID.fromString("22222222-2222-2222-2222-222222222222");
        return new TradeSnapshotPacket(
                UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"),
                1L, status,
                new TradeSnapshotPacket.PlayerSummary(self, "self"),
                new TradeSnapshotPacket.PlayerSummary(other, "other"),
                TradeSnapshotPacket.OfferSummary.empty(), TradeSnapshotPacket.OfferSummary.empty(),
                false, false, 10_000L, lockDeadline,
                TradeCapability.BUSY, TradeCapability.BUSY,
                new DeliveryPreference(DeliveryPreference.ItemDestination.AUTO,
                        DeliveryPreference.PokemonDestination.AUTO),
                null);
    }
}
