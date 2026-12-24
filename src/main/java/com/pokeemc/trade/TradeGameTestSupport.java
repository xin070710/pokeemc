package com.pokeemc.trade;

import com.pokeemc.trade.asset.DeliveryResult;
import com.pokeemc.trade.asset.ItemEscrowGateway;
import com.pokeemc.trade.asset.OperationLedger;
import com.pokeemc.trade.asset.Outcome;
import com.pokeemc.trade.asset.PlayerInventoryStore;
import com.pokeemc.trade.asset.PkmEscrowGateway;
import com.pokeemc.trade.asset.PokemonEscrowGateway;
import com.pokeemc.trade.asset.PokemonLocation;
import com.pokeemc.trade.asset.PokemonStoragePort;
import com.pokeemc.trade.asset.StoredPokemon;
import com.pokeemc.trade.asset.WalletPort;
import com.pokeemc.trade.model.DeliveryPreference;
import com.pokeemc.trade.model.ItemAsset;
import com.pokeemc.trade.model.PkmAsset;
import com.pokeemc.trade.model.PlayerTrade;
import com.pokeemc.trade.model.PokemonAsset;
import com.pokeemc.trade.model.TradeId;
import com.pokeemc.trade.model.TradeReceipt;
import com.pokeemc.trade.persistence.InboxEntry;
import com.pokeemc.trade.persistence.OperationEntry;
import com.pokeemc.trade.service.ItemEscrowPort;
import com.pokeemc.trade.service.PkmEscrowPort;
import com.pokeemc.trade.service.PokemonEscrowPort;
import com.pokeemc.trade.service.TradeRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** GameTest 用的内存仓储与 escrow 端口，避免依赖 JVM 测试源码。 */
final class TradeGameTestSupport {

    private TradeGameTestSupport() {
    }

    static ItemEscrowPort itemPort() {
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

    static PkmEscrowPort pkmPort() {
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

    static PokemonEscrowPort pokemonPort() {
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

    static PokemonStoragePort emptyPokemon() {
        return new PokemonStoragePort() {
            @Override public int partyCapacity() { return 6; }
            @Override public int boxCount() { return 0; }
            @Override public int boxCapacity(int box) { return 0; }
            @Override public int usablePartyCount() { return 0; }
            @Override public Optional<StoredPokemon> at(PokemonLocation location) { return Optional.empty(); }
            @Override public Optional<PokemonLocation> locate(UUID pokemonId) { return Optional.empty(); }
            @Override public Optional<StoredPokemon> remove(PokemonLocation location) { return Optional.empty(); }
            @Override public boolean place(PokemonLocation location, StoredPokemon stored) { return false; }
        };
    }

    static final class Repo implements TradeRepository {
        final Map<TradeId, PlayerTrade> trades = new LinkedHashMap<>();
        final Map<UUID, List<InboxEntry>> inbox = new HashMap<>();
        final Map<UUID, DeliveryPreference> prefs = new HashMap<>();
        final Map<String, OperationEntry> ops = new HashMap<>();

        @Override public Optional<PlayerTrade> getTrade(TradeId id) {
            return Optional.ofNullable(trades.get(id));
        }

        @Override public Optional<PlayerTrade> findTradeOf(UUID playerId) {
            return trades.values().stream().filter(t -> t.isParticipant(playerId)).findFirst();
        }

        @Override public Optional<TradeId> findTradeByPokemon(UUID pokemonId) {
            return Optional.empty();
        }

        @Override public void addTrade(PlayerTrade trade) {
            trades.put(trade.tradeId(), trade);
        }

        @Override public PlayerTrade updateTrade(TradeId id, UnaryOperator<PlayerTrade> transform) {
            PlayerTrade updated = transform.apply(trades.get(id));
            trades.put(id, updated);
            return updated;
        }

        @Override public boolean removeTrade(TradeId id) {
            return trades.remove(id) != null;
        }

        @Override public Optional<InboxEntry> getInboxEntry(UUID entryId) {
            return inbox.values().stream().flatMap(List::stream)
                    .filter(e -> e.entryId().equals(entryId)).findFirst();
        }

        @Override public List<InboxEntry> inboxOf(UUID playerId) {
            return new ArrayList<>(inbox.getOrDefault(playerId, List.of()));
        }

        @Override public void addInboxEntry(InboxEntry entry) {
            inbox.computeIfAbsent(entry.recipientId(), k -> new ArrayList<>()).add(entry);
        }

        @Override public void updateInboxEntry(UUID entryId, UnaryOperator<InboxEntry> transform) {
            for (List<InboxEntry> list : inbox.values()) {
                for (int i = 0; i < list.size(); i++) {
                    if (list.get(i).entryId().equals(entryId)) {
                        list.set(i, transform.apply(list.get(i)));
                        return;
                    }
                }
            }
        }

        @Override public DeliveryPreference getPreference(UUID playerId) {
            return prefs.getOrDefault(playerId, DeliveryPreference.defaults());
        }

        @Override public void setPreference(UUID playerId, DeliveryPreference preference) {
            prefs.put(playerId, preference);
        }

        private final Map<UUID, TradeReceipt> receipts = new HashMap<>();

        @Override public void addReceipt(TradeReceipt receipt) {
            receipts.put(receipt.tradeId(), receipt);
        }

        @Override public java.util.Optional<TradeReceipt> getReceipt(UUID tradeId) {
            return java.util.Optional.ofNullable(receipts.get(tradeId));
        }

        @Override public List<PlayerTrade> activeTrades() {
            return new ArrayList<>(trades.values());
        }

        @Override public Optional<OperationEntry> get(String operationId) {
            return Optional.ofNullable(ops.get(operationId));
        }

        @Override public void record(OperationEntry entry) {
            ops.put(entry.operationId(), entry);
        }

        @Override public void update(OperationEntry entry) {
            ops.put(entry.operationId(), entry);
        }
    }
}
