package com.pokeemc.trade.client;

/**
 * 无客户端时的保守字宽估计。中日韩按 9 像素，空格按 4 像素，其余按 6 像素。
 * 用来检查按钮文字和状态行会不会画出面板。
 */
public final class TradeFontWidth {

    private TradeFontWidth() {
    }

    public static int width(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int width = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == ' ') {
                width += 4;
            } else if (cp > 0x7F) {
                width += 9;
            } else {
                width += 6;
            }
        }
        return width;
    }

    public static boolean fits(String text, int maxWidth) {
        return width(text) <= maxWidth;
    }
}
