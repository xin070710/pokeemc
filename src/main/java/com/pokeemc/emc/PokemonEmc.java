package com.pokeemc.emc;

/**
 * 宝可梦本体的 EMC 估价。
 * 公式刻意保守，避免“抓了就卖”压过正常生存：基础 128，每级 +24，闪光 +512。
 * 真正兑换还要经过 {@link PokemonEmcPolicy}：传说保护与每日上限。
 */
public final class PokemonEmc {

    public static final long BASE = 128L;
    public static final long PER_LEVEL = 24L;
    public static final long SHINY_BONUS = 512L;

    private PokemonEmc() {
    }

    public static long valueOf(int level, boolean shiny) {
        int safeLevel = Math.max(1, Math.min(100, level));
        long value = EmcMath.addExact(BASE, EmcMath.multiplyExact(PER_LEVEL, safeLevel));
        if (shiny) {
            value = EmcMath.addExact(value, SHINY_BONUS);
        }
        return value;
    }
}
