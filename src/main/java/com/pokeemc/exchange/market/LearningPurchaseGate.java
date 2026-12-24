package com.pokeemc.exchange.market;

import com.pokeemc.config.PokeTradeConfig;
import com.pokeemc.exchange.history.SalesHistory;
import com.pokeemc.storage.adapter.PokeballIdentity;
import com.poketrade.api.TradeItemId;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * 学习模式购买闸门：没卖过的物品不能从交易所、转化桌或凝聚器直接拿到。
 */
public final class LearningPurchaseGate {

    private LearningPurchaseGate() {
    }

    public static boolean allows(UUID playerId, ItemStack stack) {
        if (playerId == null || stack == null || stack.isEmpty()) {
            return false;
        }
        if (PokeTradeConfig.exchangeMode() != PokeTradeConfig.ExchangeMode.LEARNING) {
            return true;
        }
        String encoded = PokeballIdentity.encode(stack);
        if (encoded == null || encoded.isBlank()) {
            return false;
        }
        try {
            return SalesHistory.hasSold(playerId, TradeItemId.parse(encoded));
        } catch (RuntimeException ignored) {
            return false;
        }
    }
}
