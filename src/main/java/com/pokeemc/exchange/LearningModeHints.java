package com.pokeemc.exchange;

/**
 * 学习模式界面提示的翻译键。界面渲染仍在客户端，但键名和空目录分流可以在没有客户端时核对。
 */
public final class LearningModeHints {

    public static final String MODE = "poketrade.exchange.mode.learning";
    public static final String TIP = "poketrade.exchange.mode.learning.tip";
    public static final String EMPTY = "poketrade.exchange.catalog.empty.learning";
    public static final String FULL_TIP = "poketrade.exchange.mode.full.tip";

    private LearningModeHints() {
    }

    public static String emptyCatalogKey(String mode) {
        return "LEARNING".equals(mode) ? EMPTY : "poketrade.exchange.search.none";
    }

    public static String tipKey(String mode) {
        if ("LEARNING".equals(mode)) {
            return TIP;
        }
        if ("FULL".equals(mode)) {
            return FULL_TIP;
        }
        return "poketrade.exchange.mode.unknown.tip";
    }
}
