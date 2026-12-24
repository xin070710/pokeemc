package com.pokeemc.trade.client;

/**
 * 交易界面的像素布局。文字行必须落在按钮上方，避免倒计时和手续费被按钮盖住。
 */
public final class TradeScreenLayout {

    public static final int WIDTH = 320;
    public static final int HEIGHT = 220;
    public static final int BUTTON_Y = HEIGHT - 40;
    public static final int BUTTON_H = 18;
    public static final int DELIVERY_Y = HEIGHT - 56;
    public static final int STATUS_Y = HEIGHT - 70;
    public static final int FEE_X = 176;
    public static final int TEXT_X = 16;

    private TradeScreenLayout() {
    }

    public static boolean statusRowClearOfButtons() {
        int textBottom = STATUS_Y + 9;
        return textBottom <= BUTTON_Y && DELIVERY_Y + 9 <= BUTTON_Y && STATUS_Y < DELIVERY_Y;
    }

    public static boolean feeColumnInsidePanel() {
        return FEE_X > TEXT_X && FEE_X < WIDTH - 16;
    }
}
