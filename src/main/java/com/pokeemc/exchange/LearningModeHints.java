package com.pokeemc.exchange;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * 学习模式界面提示的翻译键。界面渲染仍在客户端，但键名、空目录分流和换行可以在没有客户端时核对。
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

    /** 按字宽把提示拆成多行，避免空目录提示被裁成半句。 */
    public static List<String> wrap(String text, int maxWidth, ToIntFunction<String> width) {
        if (text == null || text.isBlank() || maxWidth <= 0) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            String next = current.toString() + Character.toString(cp);
            if (!current.isEmpty() && width.applyAsInt(next) > maxWidth) {
                lines.add(current.toString());
                current.setLength(0);
            }
            current.appendCodePoint(cp);
            i += Character.charCount(cp);
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        return List.copyOf(lines);
    }
}
