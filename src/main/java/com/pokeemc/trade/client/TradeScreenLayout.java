package com.pokeemc.trade.client;

/**
 * 交易界面的像素布局。文字行必须落在按钮上方，按钮点击区域不能互相重叠。
 */
public final class TradeScreenLayout {

    public static final int WIDTH = 320;
    public static final int HEIGHT = 220;
    public static final int BUTTON_Y = HEIGHT - 40;
    public static final int BUTTON_H = 18;
    public static final int DELIVERY_Y = HEIGHT - 56;
    public static final int FEE_Y = HEIGHT - 70;
    public static final int STATUS_Y = HEIGHT - 82;
    public static final int TEXT_X = 16;
    public static final int CONFIRM_X = WIDTH - 96;
    public static final int CONFIRM_W = 80;
    public static final int CANCEL_X = 16;
    public static final int CANCEL_W = 72;
    public static final int PREF_X = 96;
    public static final int PREF_W = 80;
    public static final int CLAIM_X = WIDTH - 96;
    public static final int CLAIM_W = 80;

    private TradeScreenLayout() {
    }

    public static boolean statusRowClearOfButtons() {
        int textBottom = FEE_Y + 9;
        return STATUS_Y + 9 <= FEE_Y
                && FEE_Y + 9 <= DELIVERY_Y
                && textBottom <= BUTTON_Y
                && DELIVERY_Y + 9 <= BUTTON_Y;
    }

    public static boolean actionButtonsDoNotOverlap() {
        return CANCEL_X + CANCEL_W <= PREF_X
                && PREF_X + PREF_W <= CONFIRM_X
                && CONFIRM_X + CONFIRM_W <= WIDTH;
    }

    public static boolean hitsConfirm(int localX, int localY) {
        return hits(localX, localY, CONFIRM_X, BUTTON_Y, CONFIRM_W, BUTTON_H);
    }

    public static boolean hitsCancel(int localX, int localY) {
        return hits(localX, localY, CANCEL_X, BUTTON_Y, CANCEL_W, BUTTON_H);
    }

    public static boolean hitsClaim(int localX, int localY) {
        return hits(localX, localY, CLAIM_X, BUTTON_Y, CLAIM_W, BUTTON_H);
    }

    public static boolean labelsFitButtons() {
        return TradeFontWidth.fits("确认交易", CONFIRM_W - 8)
                && TradeFontWidth.fits("取消交易", CANCEL_W - 8)
                && TradeFontWidth.fits("交付方式", PREF_W - 8)
                && TradeFontWidth.fits("领取全部", CLAIM_W - 8);
    }

    public static boolean statusLinesFitPanel() {
        return TradeFontWidth.fits("锁定提交中，剩余 3 秒", WIDTH - TEXT_X - 8)
                && TradeFontWidth.fits("手续费 左 50000 / 右 50000 PKM", WIDTH - TEXT_X - 8);
    }

    private static boolean hits(int x, int y, int rx, int ry, int rw, int rh) {
        return x >= rx && x < rx + rw && y >= ry && y < ry + rh;
    }
}
