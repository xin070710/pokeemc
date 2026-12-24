package com.pokeemc.emc;

/**
 * 宝可梦兑换 EMC 的判定结果。命令层只负责展示，规则集中在这里，便于单测。
 */
public final class PokemonSaleDecision {

    public enum Reject {
        NONE,
        PROTECTED,
        IN_TRADE,
        PER_SALE,
        DAILY
    }

    private PokemonSaleDecision() {
    }

    public static Reject evaluate(boolean untradeable, boolean legendary, boolean mythical,
                                  boolean ultraBeast, boolean egg, boolean paradox,
                                  boolean inTrade, long value, long alreadySold,
                                  long dailyCap, long perSaleCap) {
        if (untradeable || PokemonEmcPolicy.protectedPokemon(legendary, mythical, ultraBeast, egg, paradox)) {
            return Reject.PROTECTED;
        }
        if (inTrade) {
            return Reject.IN_TRADE;
        }
        if (!PokemonEmcPolicy.withinPerSaleCap(value, perSaleCap)) {
            return Reject.PER_SALE;
        }
        if (!PokemonEmcPolicy.withinDailyCap(alreadySold, value, dailyCap)) {
            return Reject.DAILY;
        }
        return Reject.NONE;
    }
}
