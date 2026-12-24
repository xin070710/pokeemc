package com.pokeemc.emc;

/**
 * 宝可梦兑换 EMC 的安全规则：传说/幻兽/究极异兽不可卖，且受每日产出上限约束。
 */
public final class PokemonEmcPolicy {

    public static final long DEFAULT_DAILY_CAP = 5_000L;

    private PokemonEmcPolicy() {
    }

    public static boolean protectedSpecies(boolean legendary, boolean mythical, boolean ultraBeast) {
        return legendary || mythical || ultraBeast;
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
}
