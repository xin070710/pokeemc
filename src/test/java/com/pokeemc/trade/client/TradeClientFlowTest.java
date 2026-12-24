package com.pokeemc.trade.client;

import com.pokeemc.trade.model.DeliveryPreference;
import com.pokeemc.trade.model.TradeCapability;
import com.pokeemc.trade.model.TradeStatus;
import com.pokeemc.trade.network.TradeDirectoryPacket;
import com.pokeemc.trade.network.TradeInboxPacket;
import com.pokeemc.trade.network.TradeSnapshotPacket;
import com.pokeemc.trade.service.InboxLine;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 等价于双客户端界面流：目录 → 邀请快照 → 锁定 → 结束 → 收件箱列表。
 */
class TradeClientFlowTest {

    private static final UUID SELF = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTHER = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID TRADE = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    @Test
    void directoryInviteLockCloseInboxFlow() {
        TradeClientState state = new TradeClientState();
        state.onDirectory(new TradeDirectoryPacket(UUID.randomUUID(),
                List.of(new TradeDirectoryPacket.PlayerDirectoryEntry(OTHER, "other", TradeCapability.AVAILABLE)),
                1, 0, 20));
        assertEquals(1, state.directory().orElseThrow().entries().size());

        state.onSnapshot(snapshot(1L, TradeStatus.INVITED));
        assertTrue(state.hasActiveTrade());
        state.onSnapshot(snapshot(2L, TradeStatus.OPEN));
        state.onSnapshot(snapshot(3L, TradeStatus.LOCKED));
        assertEquals(TradeStatus.LOCKED, state.snapshot().orElseThrow().status());

        state.onClosed(TRADE);
        assertFalse(state.hasActiveTrade());
        assertTrue(state.hasCloseHint());

        state.onInbox(new TradeInboxPacket(UUID.randomUUID(),
                List.of(new InboxLine(UUID.randomUUID(), "ITEM", "minecraft:diamond x1", "PENDING"))));
        assertEquals(1, state.inboxLines().size());
        assertEquals("minecraft:diamond x1", state.inboxLines().get(0).label());
    }

    private static TradeSnapshotPacket snapshot(long revision, TradeStatus status) {
        return new TradeSnapshotPacket(
                TRADE, revision, status,
                new TradeSnapshotPacket.PlayerSummary(SELF, "self"),
                new TradeSnapshotPacket.PlayerSummary(OTHER, "other"),
                TradeSnapshotPacket.OfferSummary.empty(), TradeSnapshotPacket.OfferSummary.empty(),
                false, false, 1_000L, 0L,
                TradeCapability.BUSY, TradeCapability.BUSY,
                new DeliveryPreference(DeliveryPreference.ItemDestination.AUTO,
                        DeliveryPreference.PokemonDestination.AUTO),
                null);
    }
}
