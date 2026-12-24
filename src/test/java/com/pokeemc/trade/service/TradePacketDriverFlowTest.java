package com.pokeemc.trade.service;

import com.pokeemc.trade.asset.DeliveryResult;
import com.pokeemc.trade.asset.ItemEscrowGateway;
import com.pokeemc.trade.asset.ItemSnapshot;
import com.pokeemc.trade.asset.OperationLedger;
import com.pokeemc.trade.asset.Outcome;
import com.pokeemc.trade.asset.PlayerInventoryStore;
import com.pokeemc.trade.asset.PkmEscrowGateway;
import com.pokeemc.trade.asset.PokemonEscrowGateway;
import com.pokeemc.trade.asset.PokemonLocation;
import com.pokeemc.trade.asset.PokemonStoragePort;
import com.pokeemc.trade.asset.WalletPort;
import com.pokeemc.trade.client.TradeClientState;
import com.pokeemc.trade.model.DeliveryPreference;
import com.pokeemc.trade.model.ItemAsset;
import com.pokeemc.trade.model.PkmAsset;
import com.pokeemc.trade.model.PlayerTrade;
import com.pokeemc.trade.model.PokemonAsset;
import com.pokeemc.trade.model.TradeError;
import com.pokeemc.trade.model.TradeStatus;
import com.pokeemc.trade.network.TradePacketDriver;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 同进程驱动两个客户端状态，走编解码后的交易包：邀请、报价、确认、锁定、成交、乱序与去重。
 */
class TradePacketDriverFlowTest {

    private static final UUID A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    private TradeServiceTest.FakeRepo repo;
    private TradeServiceTest.FakeResolver resolver;
    private TradeServiceTest.FakeClock clock;
    private TradeServiceImpl service;
    private TradeRecoveryService recovery;
    private TradeClientState clientA;
    private TradeClientState clientB;
    private TradePacketDriver driver;

    @BeforeEach
    void setUp() {
        repo = new TradeServiceTest.FakeRepo();
        resolver = new TradeServiceTest.FakeResolver();
        clock = new TradeServiceTest.FakeClock(1_000_000L);
        resolver.online.add(A);
        resolver.online.add(B);
        service = new TradeServiceImpl(repo, resolver, itemPort(), pkmPort(), pokemonPort(),
                new NoFeePolicy(), ThreadChecker.always(), clock,
                TradeCapabilityService.basic(resolver, repo));
        recovery = new TradeRecoveryService(service, repo, clock, ThreadChecker.always());
        clientA = new TradeClientState();
        clientB = new TradeClientState();
        driver = new TradePacketDriver(service, A, B, clientA, clientB);
    }

    @Test
    void encodedPacketsDriveBothClientsThroughCommit() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 2));
        resolver.inventory(B).set(0, snapshot("minecraft:emerald", 1));

        var created = driver.create(A, B);
        assertTrue(created.success());
        assertEquals(TradeStatus.INVITED, clientA.snapshot().orElseThrow().status());
        assertEquals(TradeStatus.INVITED, clientB.snapshot().orElseThrow().status());

        UUID tradeId = created.tradeId().value();
        assertTrue(driver.accept(B, tradeId, 0).success());
        long rev = driver.offerItem(A, tradeId, 1, 0, 2).revision();
        rev = driver.offerItem(B, tradeId, rev, 0, 1).revision();
        assertEquals(1, clientA.snapshot().orElseThrow().selfOffer().items().size());
        assertEquals(1, clientB.snapshot().orElseThrow().otherOffer().items().size());

        assertTrue(driver.confirm(A, tradeId, rev).success());
        assertTrue(driver.confirm(B, tradeId, rev).success());
        assertEquals(TradeStatus.LOCKED, clientA.snapshot().orElseThrow().status());
        assertEquals(TradeStatus.LOCKED, clientB.snapshot().orElseThrow().status());
        assertEquals(clientA.snapshot().orElseThrow().revision(), clientB.snapshot().orElseThrow().revision());
        assertEquals(clientA.snapshot().orElseThrow().lockDeadlineEpochMillis(),
                clientB.snapshot().orElseThrow().lockDeadlineEpochMillis());
        assertTrue(clientA.snapshot().orElseThrow().selfConfirmed());
        assertTrue(clientB.snapshot().orElseThrow().selfConfirmed());
        assertTrue(com.pokeemc.trade.client.TradeScreenModel.confirmEnabled(clientA.snapshot().orElseThrow()));
        assertTrue(com.pokeemc.trade.client.TradeScreenModel.confirmEnabled(clientB.snapshot().orElseThrow()));
        assertTrue(com.pokeemc.trade.client.TradeScreenModel.lockSecondsLeft(
                clientA.snapshot().orElseThrow(), clock.millis()) > 0);

        clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        recovery.tick();
        driver.syncClients();
        assertFalse(clientA.hasActiveTrade());
        assertFalse(clientB.hasActiveTrade());
        assertEquals(com.pokeemc.trade.network.TradeClosedPacket.REASON_COMPLETED, clientA.lastCloseReason());
        assertEquals(com.pokeemc.trade.network.TradeClosedPacket.REASON_COMPLETED, clientB.lastCloseReason());
        assertTrue(resolver.inventory(B).hasItem("minecraft:diamond", 2));
        assertTrue(resolver.inventory(A).hasItem("minecraft:emerald", 1));
    }

    @Test
    void staleConfirmAndDuplicateOfferDoNotBreakEscrow() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 4));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        UUID requestId = UUID.randomUUID();
        long rev = driver.replayOfferItem(A, requestId, tradeId, 1, 0, 4).revision();
        long replay = driver.replayOfferItem(A, requestId, tradeId, 1, 0, 4).revision();
        assertEquals(rev, replay);
        assertTrue(!resolver.inventory(A).hasItem("minecraft:diamond", 1));

        assertEquals(TradeError.STALE_REVISION, driver.confirm(B, tradeId, 1).error());
        assertEquals(TradeStatus.OPEN, clientB.snapshot().orElseThrow().status());
    }

    @Test
    void offerAfterConfirmClearsConfirmationAndNeedsFreshConfirm() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 2));
        resolver.inventory(A).set(1, snapshot("minecraft:diamond", 1));
        resolver.inventory(B).set(0, snapshot("minecraft:emerald", 1));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        long rev = driver.offerItem(A, tradeId, 1, 0, 2).revision();
        rev = driver.offerItem(B, tradeId, rev, 0, 1).revision();
        assertTrue(driver.confirm(A, tradeId, rev).success());
        assertTrue(clientA.snapshot().orElseThrow().selfConfirmed());

        long next = driver.offerItem(A, tradeId, rev, 1, 1).revision();
        assertTrue(next > rev);
        assertTrue(!clientA.snapshot().orElseThrow().selfConfirmed());
        assertTrue(!clientB.snapshot().orElseThrow().otherConfirmed());
        assertEquals(TradeError.STALE_REVISION, driver.confirm(B, tradeId, rev).error());
        assertEquals(TradeStatus.OPEN, clientA.snapshot().orElseThrow().status());
        assertTrue(driver.confirm(A, tradeId, next).success());
        assertTrue(driver.confirm(B, tradeId, next).success());
        assertEquals(TradeStatus.LOCKED, clientA.snapshot().orElseThrow().status());
        assertEquals(TradeStatus.LOCKED, clientB.snapshot().orElseThrow().status());
    }

    @Test
    void lockedTradeRejectsPreferenceAndOfferWithoutUnlocking() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 2));
        resolver.inventory(A).set(1, snapshot("minecraft:diamond", 1));
        resolver.inventory(B).set(0, snapshot("minecraft:emerald", 1));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        long rev = driver.offerItem(A, tradeId, 1, 0, 2).revision();
        rev = driver.offerItem(B, tradeId, rev, 0, 1).revision();
        assertTrue(driver.confirm(A, tradeId, rev).success());
        assertTrue(driver.confirm(B, tradeId, rev).success());
        assertEquals(TradeStatus.LOCKED, clientA.snapshot().orElseThrow().status());
        long lockedRev = clientA.snapshot().orElseThrow().revision();

        DeliveryPreference inbox = new DeliveryPreference(
                DeliveryPreference.ItemDestination.INBOX, DeliveryPreference.PokemonDestination.INBOX);
        assertEquals(TradeError.INVALID_STATE, driver.setPreference(A, tradeId, lockedRev, inbox).error());
        assertEquals(TradeError.INVALID_STATE, driver.offerItem(A, tradeId, lockedRev, 1, 1).error());
        assertEquals(TradeStatus.LOCKED, clientA.snapshot().orElseThrow().status());
        assertEquals(TradeStatus.LOCKED, clientB.snapshot().orElseThrow().status());
        assertEquals(lockedRev, clientA.snapshot().orElseThrow().revision());
        assertTrue(resolver.inventory(A).hasItem("minecraft:diamond", 1));
        assertFalse(com.pokeemc.trade.client.TradeScreenModel.preferenceEnabled(clientA.snapshot().orElseThrow()));
        assertFalse(com.pokeemc.trade.client.TradeScreenModel.offerEnabled(clientA.snapshot().orElseThrow()));
    }

    @Test
    void duplicateConfirmPacketDoesNotLockTwiceOrSwapEarly() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 2));
        resolver.inventory(B).set(0, snapshot("minecraft:emerald", 1));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        long rev = driver.offerItem(A, tradeId, 1, 0, 2).revision();
        rev = driver.offerItem(B, tradeId, rev, 0, 1).revision();

        UUID confirmId = UUID.randomUUID();
        assertTrue(driver.replayConfirm(A, confirmId, tradeId, rev).success());
        assertTrue(driver.replayConfirm(A, confirmId, tradeId, rev).success());
        assertEquals(TradeStatus.OPEN, clientA.snapshot().orElseThrow().status());
        assertTrue(clientA.snapshot().orElseThrow().selfConfirmed());
        assertTrue(driver.confirm(B, tradeId, rev).success());
        assertEquals(TradeStatus.LOCKED, clientA.snapshot().orElseThrow().status());
        assertEquals(TradeStatus.LOCKED, clientB.snapshot().orElseThrow().status());
        assertTrue(!resolver.inventory(B).hasItem("minecraft:diamond", 1));
        assertTrue(!resolver.inventory(A).hasItem("minecraft:emerald", 1));
    }

    @Test
    void offerAfterLockIsRejectedAndEscrowStaysPut() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 2));
        resolver.inventory(B).set(0, snapshot("minecraft:emerald", 1));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        long rev = driver.offerItem(A, tradeId, 1, 0, 2).revision();
        rev = driver.offerItem(B, tradeId, rev, 0, 1).revision();
        driver.confirm(A, tradeId, rev);
        driver.confirm(B, tradeId, rev);
        assertEquals(TradeStatus.LOCKED, clientA.snapshot().orElseThrow().status());
        resolver.inventory(A).set(1, snapshot("minecraft:diamond", 1));
        assertEquals(TradeError.INVALID_STATE, driver.offerItem(A, tradeId, rev, 1, 1).error());
        assertTrue(resolver.inventory(A).hasItem("minecraft:diamond", 1));
    }

    @Test
    void bothDisconnectDuringLockReturnsOffersAndClosesClients() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 2));
        resolver.inventory(B).set(0, snapshot("minecraft:emerald", 1));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        long rev = driver.offerItem(A, tradeId, 1, 0, 2).revision();
        rev = driver.offerItem(B, tradeId, rev, 0, 1).revision();
        driver.confirm(A, tradeId, rev);
        driver.confirm(B, tradeId, rev);
        resolver.online.remove(A);
        resolver.online.remove(B);
        service.onDisconnect(A);
        service.onDisconnect(B);
        driver.syncClients();
        assertTrue(!clientA.hasActiveTrade() && !clientB.hasActiveTrade());
        assertTrue(repo.getTrade(created.tradeId()).isEmpty());
        assertTrue(resolver.inventory(A).hasItem("minecraft:diamond", 2)
                || repo.inboxOf(A).stream().anyMatch(e -> e.state() != com.pokeemc.trade.persistence.InboxEntry.InboxState.DELIVERED));
        assertTrue(resolver.inventory(B).hasItem("minecraft:emerald", 1)
                || repo.inboxOf(B).stream().anyMatch(e -> e.state() != com.pokeemc.trade.persistence.InboxEntry.InboxState.DELIVERED));
    }

    @Test
    void inboxPacketListsPendingItemsAfterFullStyleCancel() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 1));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        driver.offerItem(A, tradeId, 1, 0, 1);
        resolver.online.remove(A);
        resolver.online.remove(B);
        service.onDisconnect(B);
        driver.syncClients();
        driver.requestInbox(A, clientA);
        assertEquals(service.pendingInboxCount(A), clientA.inboxLines().size());
        assertTrue(service.pendingInboxCount(A) > 0
                || resolver.inventory(A).hasItem("minecraft:diamond", 1));
        resolver.online.add(A);
        service.claim(A);
        driver.requestInbox(A, clientA);
        assertTrue(clientA.inboxLines().isEmpty());
        assertTrue(resolver.inventory(A).hasItem("minecraft:diamond", 1));
    }

    @Test
    void delayedClientCatchesUpAndIgnoresStaleOpenSnapshot() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 2));
        resolver.inventory(B).set(0, snapshot("minecraft:emerald", 1));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        long rev = driver.offerItem(A, tradeId, 1, 0, 2).revision();
        rev = driver.offerItem(B, tradeId, rev, 0, 1).revision();
        var staleOpen = clientB.snapshot().orElseThrow();

        driver.holdClientB();
        driver.confirm(A, tradeId, rev);
        driver.confirm(B, tradeId, rev);
        assertEquals(TradeStatus.LOCKED, clientA.snapshot().orElseThrow().status());
        assertEquals(TradeStatus.OPEN, clientB.snapshot().orElseThrow().status());

        driver.releaseClientB();
        assertEquals(TradeStatus.LOCKED, clientB.snapshot().orElseThrow().status());
        assertEquals(clientA.snapshot().orElseThrow().revision(), clientB.snapshot().orElseThrow().revision());
        assertEquals(clientA.snapshot().orElseThrow().lockDeadlineEpochMillis(),
                clientB.snapshot().orElseThrow().lockDeadlineEpochMillis());

        driver.deliverSnapshot(clientB, staleOpen);
        assertEquals(TradeStatus.LOCKED, clientB.snapshot().orElseThrow().status());
        assertTrue(clientB.snapshot().orElseThrow().selfConfirmed());
    }

    @Test
    void bothSidesCancelAndDuplicateCancelReturnItemsOnce() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 2));
        resolver.inventory(B).set(0, snapshot("minecraft:emerald", 1));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        long rev = driver.offerItem(A, tradeId, 1, 0, 2).revision();
        rev = driver.offerItem(B, tradeId, rev, 0, 1).revision();

        UUID cancelId = UUID.randomUUID();
        assertTrue(driver.replayCancel(A, cancelId, tradeId, rev).success());
        assertTrue(driver.replayCancel(A, cancelId, tradeId, rev).success());
        assertEquals(TradeError.TRADE_NOT_FOUND, driver.cancel(B, tradeId, rev).error());
        assertFalse(clientA.hasActiveTrade());
        assertFalse(clientB.hasActiveTrade());
        assertTrue(resolver.inventory(A).hasItem("minecraft:diamond", 2));
        assertTrue(resolver.inventory(B).hasItem("minecraft:emerald", 1));
        assertTrue(!resolver.inventory(A).hasItem("minecraft:emerald", 1));
        assertTrue(!resolver.inventory(B).hasItem("minecraft:diamond", 1));
    }

    @Test
    void inviteTimeoutClosesBothClientsAndRejectsLateAccept() {
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        assertEquals(TradeStatus.INVITED, clientA.snapshot().orElseThrow().status());
        assertEquals(TradeStatus.INVITED, clientB.snapshot().orElseThrow().status());

        clock.advance(com.pokeemc.trade.model.PlayerTrade.INVITE_TIMEOUT_MILLIS + 1);
        recovery.tick();
        driver.syncClients();

        assertFalse(clientA.hasActiveTrade());
        assertFalse(clientB.hasActiveTrade());
        assertEquals(com.pokeemc.trade.network.TradeClosedPacket.REASON_CANCELLED, clientA.lastCloseReason());
        assertEquals(com.pokeemc.trade.network.TradeClosedPacket.REASON_CANCELLED, clientB.lastCloseReason());
        assertEquals(TradeError.TRADE_NOT_FOUND, driver.accept(B, tradeId, 0).error());
    }

    @Test
    void openTimeoutClosesBothClientsAndReturnsItemsOnce() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 2));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        driver.offerItem(A, tradeId, 1, 0, 2);

        clock.advance(com.pokeemc.trade.model.PlayerTrade.DEFAULT_TIMEOUT_MILLIS + 1);
        recovery.tick();
        driver.syncClients();

        assertFalse(clientA.hasActiveTrade());
        assertFalse(clientB.hasActiveTrade());
        assertTrue(resolver.inventory(A).hasItem("minecraft:diamond", 2));
        assertTrue(!resolver.inventory(B).hasItem("minecraft:diamond", 1));
    }

    @Test
    void disconnectCancelsAndClosesBothClients() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 3));
        var created = driver.create(A, B);
        UUID tradeId = created.tradeId().value();
        driver.accept(B, tradeId, 0);
        driver.offerItem(A, tradeId, 1, 0, 3);
        resolver.online.remove(A);
        service.onDisconnect(A);
        driver.syncClients();
        assertFalse(clientA.hasActiveTrade());
        assertFalse(clientB.hasActiveTrade());
        assertTrue(resolver.inventory(A).hasItem("minecraft:diamond", 3)
                || repo.inboxOf(A).stream().anyMatch(e -> e.state() != com.pokeemc.trade.persistence.InboxEntry.InboxState.DELIVERED));
    }

    private static ItemSnapshot snapshot(String itemId, int count) {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", itemId);
        nbt.putByte("Count", (byte) count);
        return new ItemSnapshot(itemId, count, nbt);
    }

    private static ItemEscrowPort itemPort() {
        return new ItemEscrowPort() {
            @Override
            public Outcome<ItemEscrowGateway.PreparedItem> prepare(PlayerInventoryStore store, int slot, int count, UUID owner) {
                return ItemEscrowGateway.prepare(store, slot, count, owner);
            }
            @Override
            public Outcome<ItemEscrowGateway.EscrowedItem> remove(PlayerInventoryStore store, ItemEscrowGateway.PreparedItem prepared, UUID owner) {
                return ItemEscrowGateway.remove(store, prepared, owner);
            }
            @Override
            public Outcome<Void> cancel(PlayerInventoryStore store, ItemEscrowGateway.PreparedItem prepared) {
                return ItemEscrowGateway.cancel(store, prepared);
            }
            @Override
            public DeliveryResult deliver(PlayerInventoryStore store, ItemAsset asset, DeliveryPreference.ItemDestination destination) {
                return ItemEscrowGateway.deliver(store, asset, destination);
            }
        };
    }

    private static PkmEscrowPort pkmPort() {
        return new PkmEscrowPort() {
            @Override
            public Outcome<PkmAsset> escrow(WalletPort port, OperationLedger ledger, UUID tradeId, UUID owner, long amount, String operationId, long now) {
                return PkmEscrowGateway.escrow(port, ledger, tradeId, owner, amount, operationId, now);
            }
            @Override
            public Outcome<Void> settle(WalletPort port, OperationLedger ledger, PkmAsset asset, UUID recipient, UUID tradeId, String operationId, long now) {
                return PkmEscrowGateway.settle(port, ledger, asset, recipient, tradeId, operationId, now);
            }
            @Override
            public Outcome<Void> refund(WalletPort port, OperationLedger ledger, PkmAsset asset, UUID tradeId, String operationId, long now) {
                return PkmEscrowGateway.refund(port, ledger, asset, tradeId, operationId, now);
            }
        };
    }

    private static PokemonEscrowPort pokemonPort() {
        return new PokemonEscrowPort() {
            @Override
            public Outcome<PokemonEscrowGateway.PreparedPokemon> prepare(PokemonStoragePort port, PokemonLocation location, UUID owner, boolean alreadyEscrowed) {
                return PokemonEscrowGateway.prepare(port, location, owner, alreadyEscrowed);
            }
            @Override
            public Outcome<PokemonEscrowGateway.EscrowedPokemon> remove(PokemonStoragePort port, PokemonEscrowGateway.PreparedPokemon prepared, UUID owner) {
                return PokemonEscrowGateway.remove(port, prepared, owner);
            }
            @Override
            public DeliveryResult deliver(PokemonStoragePort port, PokemonAsset asset, DeliveryPreference.PokemonDestination destination) {
                return PokemonEscrowGateway.deliver(port, asset, destination);
            }
        };
    }
}
