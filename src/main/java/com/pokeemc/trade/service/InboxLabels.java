package com.pokeemc.trade.service;

import com.pokeemc.trade.model.ItemAsset;
import com.pokeemc.trade.model.PkmAsset;
import com.pokeemc.trade.model.PokemonAsset;
import com.pokeemc.trade.model.TradeAsset;
import com.pokeemc.trade.persistence.InboxEntry;

/** 把收件箱资产压成玩家能看懂的一行字。 */
public final class InboxLabels {

    private InboxLabels() {
    }

    public static InboxLine lineOf(InboxEntry entry) {
        TradeAsset asset = entry.asset();
        return new InboxLine(entry.entryId(), asset.kind(), labelOf(asset), entry.state().name());
    }

    public static String labelOf(TradeAsset asset) {
        return switch (asset) {
            case ItemAsset item -> itemLabel(item);
            case PkmAsset pkm -> "PKM " + pkm.amount();
            case PokemonAsset pokemon -> pokemonLabel(pokemon);
        };
    }

    private static String itemLabel(ItemAsset item) {
        String id = item.stackNbt().getString("id");
        int count = item.stackNbt().contains("Count")
                ? item.stackNbt().getByte("Count") & 0xFF
                : item.stackNbt().getInt("count");
        if (id == null || id.isBlank()) {
            id = "item";
        }
        if (count <= 0) {
            count = 1;
        }
        return id + " x" + count;
    }

    private static String pokemonLabel(PokemonAsset pokemon) {
        String species = pokemon.pokemonNbt().getString("Species");
        if (species == null || species.isBlank()) {
            species = pokemon.pokemonNbt().getString("species");
        }
        if (species == null || species.isBlank()) {
            species = "pokemon";
        }
        int level = pokemon.pokemonNbt().getInt("Level");
        if (level <= 0) {
            level = pokemon.pokemonNbt().getInt("level");
        }
        return level > 0 ? species + " Lv" + level : species;
    }
}
