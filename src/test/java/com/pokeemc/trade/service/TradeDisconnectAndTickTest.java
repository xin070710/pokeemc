package com.pokeemc.trade.service;

import com.pokeemc.trade.asset.DeliveryResult;
import com.pokeemc.trade.asset.ItemEscrowGateway;
import com.pokeemc.trade.asset.ItemSnapshot;
import com.pokeemc.trade.asset.OperationLedger;
import com.pokeemc.trade.asset.Outcome;
import com.pokeemc.trade.asset.PkmEscrowGateway;
import com.pokeemc.trade.asset.PlayerInventoryStore;
import com.pokeemc.trade.asset.PokemonEscrowGateway;
import com.pokeemc.trade.asset.PokemonLocation;
import com.pokeemc.trade.asset.PokemonStoragePort;
import com.pokeemc.trade.asset.StoredPokemon;
import com.pokeemc.trade.asset.WalletAccount;
import com.pokeemc.trade.asset.WalletPort;
import com.pokeemc.trade.model.DeliveryPreference;
import com.pokeemc.trade.model.ItemAsset;
import com.pokeemc.trade.model.PkmAsset;
import com.pokeemc.trade.model.PlayerTrade;
import com.pokeemc.trade.model.PokemonAsset;
import com.pokeemc.trade.model.TradeAsset;
import com.pokeemc.trade.model.TradeId;
import com.pokeemc.trade.model.TradeStatus;
import com.pokeemc.trade.persistence.InboxEntry;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Round 1：锁定到期必须在游戏 tick 中提交；掉线（含双方掉线）不得复制或吞掉托管资产。
 */
class TradeDisconnectAndTickTest {

    private static final UUID A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final long NOW = 1_000_000L;

    private TradeServiceTest.FakeRepo repo;
    private TradeServiceTest.FakeResolver resolver;
    private TradeServiceTest.FakeClock clock;
    private TradeServiceImpl service;
    private TradeRecoveryService recovery;

    @BeforeEach
    void setUp() {
        repo = new TradeServiceTest.FakeRepo();
        resolver = new TradeServiceTest.FakeResolver();
        clock = new TradeServiceTest.FakeClock(NOW);
        resolver.online.add(A);
        resolver.online.add(B);
        service = new TradeServiceImpl(repo, resolver, itemPort(), pkmPort(), pokemonPort(),
                new NoFeePolicy(), ThreadChecker.always(), clock,
                TradeCapabilityService.basic(resolver, repo));
        recovery = new TradeRecoveryService(service, repo, clock, ThreadChecker.always());
    }

    @Test
    void tickCommitsLockedTradeAfterCountdown() {
        TradeId id = lockedTradeWithItems();
        clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);

        recovery.tick();

        assertTrue(repo.getTrade(id).isEmpty(), "lock expiry must commit during live tick");
        assertTrue(resolver.inventory(B).hasItem("minecraft:diamond", 10));
        assertTrue(resolver.inventory(A).hasItem("minecraft:emerald", 5));
        assertNoDuplicateAssets();
    }

    @Test
    void disconnectDuringOpenCancelsAndReturnsEscrow() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 10));
        TradeId id = openTrade();
        service.offerItem(A, id, 1, 0, 10);
        resolver.online.remove(A);

        service.onDisconnect(A);

        assertTrue(repo.getTrade(id).isEmpty());
        assertTrue(resolver.inventory(A).hasItem("minecraft:diamond", 10)
                || inboxHas(A, "minecraft:diamond", 10));
        assertNoDuplicateAssets();
    }

    @Test
    void bothPlayersDisconnectDuringLockReturnsBothOffers() {
        TradeId id = lockedTradeWithItems();
        resolver.online.remove(A);
        resolver.online.remove(B);

        service.onDisconnect(A);
        service.onDisconnect(B);

        assertTrue(repo.getTrade(id).isEmpty());
        assertTrue(resolver.inventory(A).hasItem("minecraft:diamond", 10) || inboxHas(A, "minecraft:diamond", 10));
        assertTrue(resolver.inventory(B).hasItem("minecraft:emerald", 5) || inboxHas(B, "minecraft:emerald", 5));
        assertNoDuplicateAssets();
    }

    @Test
    void disconnectAfterCommitDoesNotRollBackOwnership() {
        TradeId id = lockedTradeWithItems();
        clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        assertTrue(service.commit(id).success());
        resolver.online.remove(A);
        resolver.online.remove(B);

        service.onDisconnect(A);
        service.onDisconnect(B);

        assertTrue(resolver.inventory(B).hasItem("minecraft:diamond", 10) || inboxHas(B, "minecraft:diamond", 10));
        assertTrue(resolver.inventory(A).hasItem("minecraft:emerald", 5) || inboxHas(A, "minecraft:emerald", 5));
        assertNoDuplicateAssets();
    }

    @Test
    void tickCancelsOpenTradeWhenParticipantOffline() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 4));
        TradeId id = openTrade();
        service.offerItem(A, id, 1, 0, 4);
        resolver.online.remove(B);

        recovery.tick();

        assertTrue(repo.getTrade(id).isEmpty());
        assertTrue(resolver.inventory(A).hasItem("minecraft:diamond", 4) || inboxHas(A, "minecraft:diamond", 4));
        assertNoDuplicateAssets();
    }

    private boolean inboxHas(UUID player, String itemId, int count) {
        int total = 0;
        for (InboxEntry entry : repo.inboxOf(player)) {
            if (entry.asset() instanceof ItemAsset item
                    && itemId.equals(item.stackNbt().getString("id"))) {
                total += item.stackNbt().getByte("Count") & 0xFF;
            }
        }
        return total >= count;
    }

    private TradeId lockedTradeWithItems() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 10));
        resolver.inventory(B).set(0, snapshot("minecraft:emerald", 5));
        TradeId id = openTrade();
        long rev = service.offerItem(A, id, 1, 0, 10).revision();
        rev = service.offerItem(B, id, rev, 0, 5).revision();
        service.confirm(A, id, rev);
        service.confirm(B, id, rev);
        assertEquals(TradeStatus.LOCKED, repo.getTrade(id).orElseThrow().status());
        return id;
    }

    private TradeId openTrade() {
        TradeId id = service.invite(A, B).tradeId();
        service.accept(B, id, 0);
        return id;
    }

    private void assertNoDuplicateAssets() {
        Set<UUID> seen = new HashSet<>();
        for (PlayerTrade trade : repo.activeTrades()) {
            for (TradeAsset a : trade.leftOffer().allAssets()) {
                assertTrue(seen.add(a.assetId()), "duplicate asset " + a.assetId());
            }
            for (TradeAsset a : trade.rightOffer().allAssets()) {
                assertTrue(seen.add(a.assetId()), "duplicate asset " + a.assetId());
            }
        }
        for (List<InboxEntry> entries : repo.inbox.values()) {
            for (InboxEntry e : entries) {
                assertTrue(seen.add(e.asset().assetId()), "duplicate inbox asset " + e.asset().assetId());
            }
        }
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
            public Outcome<ItemEscrowGateway.PreparedItem> prepare(PlayerInventoryStore store, int slot,
                                                                    int count, UUID owner) {
                return ItemEscrowGateway.prepare(store, slot, count, owner);
            }

            @Override
            public Outcome<ItemEscrowGateway.EscrowedItem> remove(PlayerInventoryStore store,
                                                                  ItemEscrowGateway.PreparedItem prepared,
                                                                  UUID owner) {
                return ItemEscrowGateway.remove(store, prepared, owner);
            }

            @Override
            public Outcome<Void> cancel(PlayerInventoryStore store, ItemEscrowGateway.PreparedItem prepared) {
                return ItemEscrowGateway.cancel(store, prepared);
            }

            @Override
            public DeliveryResult deliver(PlayerInventoryStore store, ItemAsset asset,
                                          DeliveryPreference.ItemDestination destination) {
                return ItemEscrowGateway.deliver(store, asset, destination);
            }
        };
    }

    private static PkmEscrowPort pkmPort() {
        return new PkmEscrowPort() {
            @Override
            public Outcome<PkmAsset> escrow(WalletPort port, OperationLedger ledger, UUID tradeId,
                                            UUID owner, long amount, String operationId, long now) {
                return PkmEscrowGateway.escrow(port, ledger, tradeId, owner, amount, operationId, now);
            }

            @Override
            public Outcome<Void> settle(WalletPort port, OperationLedger ledger, PkmAsset asset, UUID recipient,
                                        UUID tradeId, String operationId, long now) {
                return PkmEscrowGateway.settle(port, ledger, asset, recipient, tradeId, operationId, now);
            }

            @Override
            public Outcome<Void> refund(WalletPort port, OperationLedger ledger, PkmAsset asset,
                                        UUID tradeId, String operationId, long now) {
                return PkmEscrowGateway.refund(port, ledger, asset, tradeId, operationId, now);
            }
        };
    }

    private static PokemonEscrowPort pokemonPort() {
        return new PokemonEscrowPort() {
            @Override
            public Outcome<PokemonEscrowGateway.PreparedPokemon> prepare(PokemonStoragePort port,
                                                                         PokemonLocation location,
                                                                         UUID owner, boolean alreadyEscrowed) {
                return PokemonEscrowGateway.prepare(port, location, owner, alreadyEscrowed);
            }

            @Override
            public Outcome<PokemonEscrowGateway.EscrowedPokemon> remove(PokemonStoragePort port,
                                                                        PokemonEscrowGateway.PreparedPokemon prepared,
                                                                        UUID owner) {
                return PokemonEscrowGateway.remove(port, prepared, owner);
            }

            @Override
            public DeliveryResult deliver(PokemonStoragePort port, PokemonAsset asset,
                                          DeliveryPreference.PokemonDestination destination) {
                return PokemonEscrowGateway.deliver(port, asset, destination);
            }
        };
    }
}
