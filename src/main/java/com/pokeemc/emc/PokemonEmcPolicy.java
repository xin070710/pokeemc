package com.pokeemc.emc;

/**
 * 宝可梦兑换 EMC 的安全规则：传说/幻兽/究极异兽/蛋/悖谬种不可卖，
 * 且同时受单笔上限与每日产出上限约束。
 */
public final class PokemonEmcPolicy {

    public static final long DEFAULT_DAILY_CAP = 5_000L;
    public static final long DEFAULT_PER_SALE_CAP = 3_000L;

    private PokemonEmcPolicy() {
    }

    public static boolean protectedSpecies(boolean legendary, boolean mythical, boolean ultraBeast) {
        return protectedPokemon(legendary, mythical, ultraBeast, false, false);
    }

    public static boolean protectedPokemon(boolean legendary, boolean mythical, boolean ultraBeast,
                                           boolean egg, boolean paradox) {
        return legendary || mythical || ultraBeast || egg || paradox;
    }

    public static boolean withinDailyCap(long alreadySold, long value, long dailyCap) {
        if (value <= 0 || dailyCap <= 0) {
            return false;
        }
        try {
            return EmcMath.addExact(alreadySold, value) <= dailyCap;
        } catch (ArithmeticException overflow) {
            return false;
        }
    }

    public static boolean withinPerSaleCap(long value, long perSaleCap) {
        return value > 0 && perSaleCap > 0 && value <= perSaleCap;
    }

    /** 用不会因睡觉跳变的游戏刻划分“天”，避免睡觉刷新每日额度。 */
    public static long saleDay(long gameTime) {
        return Math.max(0L, gameTime) / 24_000L;
    }
}
