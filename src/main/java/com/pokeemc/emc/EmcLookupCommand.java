package com.pokeemc.emc;

import com.mojang.brigadier.CommandDispatcher;
import com.pokeemc.exchange.price.ExchangePriceService;
import com.pokeemc.storage.adapter.PokeballIdentity;
import com.poketrade.api.TradeItemId;
import com.poketrade.api.price.PriceQuote;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /poketrade emc}：查看手持物品的 EMC/PKM 买价、卖价与整叠价值。
 * 这是宝可梦世界里等价交换的日常入口，不打开交易所也能估价。
 */
public final class EmcLookupCommand {

    private EmcLookupCommand() {
    }

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(
                Commands.literal("poketrade")
                        .then(Commands.literal("emc")
                                .executes(ctx -> lookupHeld(ctx.getSource()))
                                .then(Commands.literal("party")
                                        .executes(ctx -> lookupParty(ctx.getSource())))
                                .then(Commands.literal("pc")
                                        .executes(ctx -> lookupPc(ctx.getSource())))
                                .then(Commands.literal("sellparty")
                                        .then(Commands.argument("slot",
                                                        com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 6))
                                                .executes(ctx -> sellParty(ctx.getSource(),
                                                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "slot"),
                                                        false))
                                                .then(Commands.literal("confirm")
                                                        .executes(ctx -> sellParty(ctx.getSource(),
                                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "slot"),
                                                                true)))))
                                .then(Commands.literal("sellstatus")
                                        .executes(ctx -> sellStatus(ctx.getSource())))
                                .then(Commands.literal("sellpc")
                                        .then(Commands.argument("box",
                                                        com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 40))
                                                .then(Commands.argument("slot",
                                                                com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 30))
                                                        .executes(ctx -> sellPc(ctx.getSource(),
                                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "box"),
                                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "slot"),
                                                                false))
                                                        .then(Commands.literal("confirm")
                                                                .executes(ctx -> sellPc(ctx.getSource(),
                                                                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "box"),
                                                                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "slot"),
                                                                        true))))))));
    }

    private static int lookupHeld(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(Component.translatable("command.poketrade.emc.player_only"));
            return 0;
        }
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            source.sendFailure(Component.translatable("command.poketrade.emc.empty_hand"));
            return 0;
        }
        TradeItemId id;
        try {
            String encoded = PokeballIdentity.encode(held);
            if (encoded == null) {
                encoded = held.getItemHolder().getRegisteredName();
            }
            id = TradeItemId.parse(encoded);
        } catch (IllegalArgumentException ex) {
            source.sendFailure(Component.translatable("command.poketrade.emc.unpriced",
                    held.getHoverName()));
            return 0;
        }
        var quote = ExchangePriceService.forServer().quote(id);
        if (quote.isEmpty() || quote.get().buyPrice() <= 0 && quote.get().sellPrice() <= 0) {
            long pkm = PKMManager.getPkm(held);
            if (pkm < 0) {
                source.sendFailure(Component.translatable("command.poketrade.emc.unpriced",
                        held.getHoverName()));
                return 0;
            }
            long stack = EmcMath.multiplySaturating(pkm, held.getCount());
            source.sendSuccess(() -> Component.translatable("command.poketrade.emc.value",
                    held.getHoverName(), pkm, held.getCount(), stack), false);
            return 1;
        }
        PriceQuote q = quote.get();
        long stackBuy = q.buyPrice() > 0 ? EmcMath.multiplySaturating(q.buyPrice(), held.getCount()) : 0L;
        long stackSell = q.sellPrice() > 0 ? EmcMath.multiplySaturating(q.sellPrice(), held.getCount()) : 0L;
        source.sendSuccess(() -> Component.translatable("command.poketrade.emc.quote",
                held.getHoverName(), q.buyPrice(), q.sellPrice(), held.getCount(), stackBuy, stackSell), false);
        return 1;
    }

    private static int lookupParty(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(Component.translatable("command.poketrade.emc.player_only"));
            return 0;
        }
        if (!net.neoforged.fml.ModList.get().isLoaded("pixelmon")) {
            source.sendFailure(Component.translatable("command.poketrade.emc.party_unavailable"));
            return 0;
        }
        var party = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPartyNow(player);
        long total = 0;
        int counted = 0;
        for (int i = 0; i < 6; i++) {
            var pokemon = party.get(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, i));
            if (pokemon == null) {
                continue;
            }
            long value = PokemonEmc.valueOf(pokemon.getPokemonLevel(), pokemon.isShiny());
            total = EmcMath.addExact(total, value);
            counted++;
            int slot = i + 1;
            String name = pokemon.getSpecies().getName();
            source.sendSuccess(() -> Component.translatable(
                    "command.poketrade.emc.party_slot", slot, name, pokemon.getPokemonLevel(), value), false);
        }
        if (counted == 0) {
            source.sendFailure(Component.translatable("command.poketrade.emc.party_empty"));
            return 0;
        }
        long partyTotal = total;
        int partyCount = counted;
        source.sendSuccess(() -> Component.translatable(
                "command.poketrade.emc.party_total", partyCount, partyTotal), false);
        return 1;
    }

    private static int lookupPc(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(Component.translatable("command.poketrade.emc.player_only"));
            return 0;
        }
        if (!net.neoforged.fml.ModList.get().isLoaded("pixelmon")) {
            source.sendFailure(Component.translatable("command.poketrade.emc.party_unavailable"));
            return 0;
        }
        var pc = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPCForPlayerNow(player);
        long total = 0;
        int counted = 0;
        int sellable = 0;
        for (int box = 0; box < pc.getBoxCount(); box++) {
            var pcBox = pc.getBox(box);
            for (int slot = 0; slot < pcBox.maxSize(); slot++) {
                var pokemon = pc.get(box, slot);
                if (pokemon == null) {
                    continue;
                }
                long value = PokemonEmc.valueOf(pokemon.getPokemonLevel(), pokemon.isShiny());
                total = EmcMath.addExact(total, value);
                counted++;
                boolean blocked = pokemon.isUntradeable()
                        || PokemonEmcPolicy.protectedPokemon(pokemon.isLegendary(), pokemon.isMythical(),
                        pokemon.isUltraBeast(), pokemon.isEgg(), pokemon.isParadox());
                if (!blocked) {
                    sellable++;
                }
            }
        }
        if (counted == 0) {
            source.sendFailure(Component.translatable("command.poketrade.emc.pc_empty"));
            return 0;
        }
        long pcTotal = total;
        int pcCount = counted;
        int pcSellable = sellable;
        source.sendSuccess(() -> Component.translatable(
                "command.poketrade.emc.pc_total", pcCount, pcTotal, pcSellable), false);
        return 1;
    }

    private static int sellParty(CommandSourceStack source, int slot1Based, boolean confirm) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(Component.translatable("command.poketrade.emc.player_only"));
            return 0;
        }
        if (!net.neoforged.fml.ModList.get().isLoaded("pixelmon")) {
            source.sendFailure(Component.translatable("command.poketrade.emc.party_unavailable"));
            return 0;
        }
        var party = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPartyNow(player);
        int slot = slot1Based - 1;
        var pokemon = party.get(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, slot));
        if (pokemon == null) {
            source.sendFailure(Component.translatable("command.poketrade.emc.sell_empty", slot1Based));
            return 0;
        }
        int usable = 0;
        for (int i = 0; i < 6; i++) {
            var other = party.get(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, i));
            if (other != null && !other.isUntradeable()) {
                usable++;
            }
        }
        if (usable <= 1) {
            source.sendFailure(Component.translatable("command.poketrade.emc.sell_last"));
            return 0;
        }
        var position = new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, slot);
        return sellStored(source, player, pokemon, confirm, false,
                () -> party.set(position, null),
                () -> party.set(position, pokemon));
    }

    private static int sellPc(CommandSourceStack source, int box1Based, int slot1Based, boolean confirm) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(Component.translatable("command.poketrade.emc.player_only"));
            return 0;
        }
        if (!net.neoforged.fml.ModList.get().isLoaded("pixelmon")) {
            source.sendFailure(Component.translatable("command.poketrade.emc.party_unavailable"));
            return 0;
        }
        var pc = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPCForPlayerNow(player);
        int box = box1Based - 1;
        int slot = slot1Based - 1;
        if (box < 0 || box >= pc.getBoxCount()) {
            source.sendFailure(Component.translatable("command.poketrade.emc.sell_pc_empty", box1Based, slot1Based));
            return 0;
        }
        var pcBox = pc.getBox(box);
        if (slot < 0 || slot >= pcBox.maxSize()) {
            source.sendFailure(Component.translatable("command.poketrade.emc.sell_pc_empty", box1Based, slot1Based));
            return 0;
        }
        var pokemon = pc.get(box, slot);
        if (pokemon == null) {
            source.sendFailure(Component.translatable("command.poketrade.emc.sell_pc_empty", box1Based, slot1Based));
            return 0;
        }
        return sellStored(source, player, pokemon, confirm, true,
                () -> pc.set(box, slot, null),
                () -> pc.set(box, slot, pokemon));
    }

    private static int sellStored(CommandSourceStack source, ServerPlayer player,
                                  com.pixelmonmod.pixelmon.api.pokemon.Pokemon pokemon,
                                  boolean confirm, boolean fromPc, Runnable remove, Runnable restore) {
        var trade = com.pokeemc.trade.service.TradeRuntime.service();
        boolean inTrade = trade != null && trade.snapshot(player.getUUID()).isPresent();
        long value = PokemonEmc.valueOf(pokemon.getPokemonLevel(), pokemon.isShiny());
        long day = PokemonEmcPolicy.saleDay(player.level().getGameTime());
        var tag = player.getPersistentData();
        if (tag.getLong("pokeemc_emc_day") != day) {
            tag.putLong("pokeemc_emc_day", day);
            tag.putLong("pokeemc_emc_sold", 0L);
        }
        long already = tag.getLong("pokeemc_emc_sold");
        long cap = com.pokeemc.config.PokeTradeConfig.pokemonSellDailyCap();
        long perSale = com.pokeemc.config.PokeTradeConfig.pokemonSellPerSaleCap();
        PokemonSaleDecision.Reject reject = PokemonSaleDecision.evaluate(
                pokemon.isUntradeable(), pokemon.isLegendary(), pokemon.isMythical(),
                pokemon.isUltraBeast(), pokemon.isEgg(), pokemon.isParadox(),
                inTrade, value, already, cap, perSale);
        if (reject == PokemonSaleDecision.Reject.PROTECTED) {
            source.sendFailure(Component.translatable("command.poketrade.emc.sell_protected",
                    pokemon.getSpecies().getName()));
            return 0;
        }
        if (reject == PokemonSaleDecision.Reject.IN_TRADE) {
            source.sendFailure(Component.translatable("command.poketrade.emc.sell_in_trade"));
            return 0;
        }
        if (reject == PokemonSaleDecision.Reject.PER_SALE) {
            source.sendFailure(Component.translatable("command.poketrade.emc.sell_per_sale", perSale));
            return 0;
        }
        if (reject == PokemonSaleDecision.Reject.DAILY) {
            source.sendFailure(Component.translatable("command.poketrade.emc.sell_cap", cap));
            return 0;
        }
        if (!confirm) {
            source.sendSuccess(() -> Component.translatable(
                    "command.poketrade.emc.sell_preview", pokemon.getSpecies().getName(), value), false);
            return 1;
        }
        String name = pokemon.getSpecies().getName();
        remove.run();
        if (!com.pokeemc.economy.PixelmonWallet.add(player, value)) {
            restore.run();
            source.sendFailure(Component.translatable("command.poketrade.emc.sell_wallet"));
            return 0;
        }
        tag.putLong("pokeemc_emc_sold", already + value);
        source.sendSuccess(() -> Component.translatable(
                "command.poketrade.emc.sell_ok", name, value, cap - already - value), false);
        PartyQuote remain = partyQuote(player);
        source.sendSuccess(() -> Component.translatable(
                "command.poketrade.emc.sell_remain_party", remain.count(), remain.total()), false);
        if (fromPc) {
            PcQuote pcRemain = pcQuote(player);
            source.sendSuccess(() -> Component.translatable(
                    "command.poketrade.emc.sell_remain_pc", pcRemain.sellable()), false);
        }
        return 1;
    }

    private static PcQuote pcQuote(ServerPlayer player) {
        var pc = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPCForPlayerNow(player);
        int sellable = 0;
        if (pc != null) {
            for (int box = 0; box < pc.getBoxCount(); box++) {
                var pcBox = pc.getBox(box);
                for (int slot = 0; slot < pcBox.maxSize(); slot++) {
                    var pokemon = pc.get(box, slot);
                    if (pokemon == null) {
                        continue;
                    }
                    boolean blocked = pokemon.isUntradeable()
                            || PokemonEmcPolicy.protectedPokemon(pokemon.isLegendary(), pokemon.isMythical(),
                            pokemon.isUltraBeast(), pokemon.isEgg(), pokemon.isParadox());
                    if (!blocked) {
                        sellable++;
                    }
                }
            }
        }
        return new PcQuote(sellable);
    }

    private record PcQuote(int sellable) {
    }

    private static PartyQuote partyQuote(ServerPlayer player) {
        var party = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPartyNow(player);
        long total = 0;
        int counted = 0;
        if (party != null) {
            for (int i = 0; i < 6; i++) {
                var pokemon = party.get(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, i));
                if (pokemon == null) {
                    continue;
                }
                total = EmcMath.addExact(total, PokemonEmc.valueOf(pokemon.getPokemonLevel(), pokemon.isShiny()));
                counted++;
            }
        }
        return new PartyQuote(counted, total);
    }

    private record PartyQuote(int count, long total) {
    }

    private static int sellStatus(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(Component.translatable("command.poketrade.emc.player_only"));
            return 0;
        }
        long day = PokemonEmcPolicy.saleDay(player.level().getGameTime());
        var tag = player.getPersistentData();
        long already = tag.getLong("pokeemc_emc_day") == day ? tag.getLong("pokeemc_emc_sold") : 0L;
        long cap = com.pokeemc.config.PokeTradeConfig.pokemonSellDailyCap();
        long perSale = com.pokeemc.config.PokeTradeConfig.pokemonSellPerSaleCap();
        long left = Math.max(0L, cap - already);
        source.sendSuccess(() -> Component.translatable(
                "command.poketrade.emc.sell_status", already, cap, left, perSale), false);
        return 1;
    }
}
