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
                                        .executes(ctx -> lookupParty(ctx.getSource())))));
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
}
