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
import com.pokeemc.trade.model.DeliveryPreference;
import com.pokeemc.trade.model.ItemAsset;
import com.pokeemc.trade.model.PkmAsset;
import com.pokeemc.trade.model.PlayerTrade;
import com.pokeemc.trade.model.PokemonAsset;
import com.pokeemc.trade.model.TradeId;
import com.pokeemc.trade.model.TradeStatus;
import com.pokeemc.trade.client.TradeClientState;
import com.pokeemc.trade.network.TradeSnapshotProjection;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 用两个客户端状态机模拟双端交易界面：邀请、报价、确认、锁定、成交、关闭。
 */
class TradeDualClientFlowTest {

    private static final UUID A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    private TradeServiceTest.FakeRepo repo;
    private TradeServiceTest.FakeResolver resolver;
    private TradeServiceTest.FakeClock clock;
    private TradeServiceImpl service;
    private TradeRecoveryService recovery;
    private final TradeClientState clientA = new TradeClientState();
    private final TradeClientState clientB = new TradeClientState();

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
    }

    @Test
    void twoClientsSeeInviteOfferLockAndClose() {
        resolver.inventory(A).set(0, snapshot("minecraft:diamond", 2));
        resolver.inventory(B).set(0, snapshot("minecraft:emerald", 1));

        TradeId id = service.invite(A, B).tradeId();
        syncClients();
        assertEquals(TradeStatus.INVITED, clientA.snapshot().orElseThrow().status());
        assertEquals(TradeStatus.INVITED, clientB.snapshot().orElseThrow().status());

        service.accept(B, id, 0);
        long rev = service.offerItem(A, id, 1, 0, 2).revision();
        rev = service.offerItem(B, id, rev, 0, 1).revision();
        syncClients();
        assertEquals(1, clientA.snapshot().orElseThrow().selfOffer().items().size());
        assertEquals(1, clientB.snapshot().orElseThrow().otherOffer().items().size());

        service.confirm(A, id, rev);
        service.confirm(B, id, rev);
        syncClients();
        assertEquals(TradeStatus.LOCKED, clientA.snapshot().orElseThrow().status());
        assertEquals(TradeStatus.LOCKED, clientB.snapshot().orElseThrow().status());

        clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        recovery.tick();
        clientA.onClosed(id.value());
        clientB.onClosed(id.value());
        assertFalse(clientA.hasActiveTrade());
        assertFalse(clientB.hasActiveTrade());
        assertTrue(resolver.inventory(B).hasItem("minecraft:diamond", 2));
        assertTrue(resolver.inventory(A).hasItem("minecraft:emerald", 1));
    }

    private void syncClients() {
        service.snapshot(A).ifPresent(s -> clientA.onSnapshot(TradeSnapshotProjection.project(s, "A", "B")));
        service.snapshot(B).ifPresent(s -> clientB.onSnapshot(TradeSnapshotProjection.project(s, "B", "A")));
    }

    private static ItemSnapshot snapshot(String itemId, int count) {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", itemId);
        nbt.putByte("Count", (byte) count);
        return new ItemSnapshot(itemId, count, nbt);
    }

    private static com.pokeemc.trade.service.ItemEscrowPort itemPort() {
        return new com.pokeemc.trade.service.ItemEscrowPort() {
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

    private static com.pokeemc.trade.service.PkmEscrowPort pkmPort() {
        return new com.pokeemc.trade.service.PkmEscrowPort() {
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

    private static com.pokeemc.trade.service.PokemonEscrowPort pokemonPort() {
        return new com.pokeemc.trade.service.PokemonEscrowPort() {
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
