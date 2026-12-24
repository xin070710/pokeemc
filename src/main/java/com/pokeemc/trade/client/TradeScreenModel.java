package com.pokeemc.trade.client;

import com.pokeemc.trade.model.TradeStatus;
import com.pokeemc.trade.network.TradeSnapshotPacket;

/**
 * 交易界面的可测规则：确认按钮是否可用、锁定剩余秒数、关闭后是否提示收件箱。
 * 真正的按钮渲染仍要在图形客户端里看，但这些判断可以在没有客户端时验证。
 */
public final class TradeScreenModel {

    private TradeScreenModel() {
    }

    public static boolean confirmEnabled(TradeSnapshotPacket snapshot) {
        if (snapshot == null) {
            return false;
        }
        return snapshot.status() == TradeStatus.OPEN || snapshot.status() == TradeStatus.LOCKED;
    }

    public static boolean cancelEnabled(TradeSnapshotPacket snapshot) {
        return snapshot != null && snapshot.status().cancellable();
    }

    public static long lockSecondsLeft(TradeSnapshotPacket snapshot, long nowEpochMillis) {
        if (snapshot == null || snapshot.status() != TradeStatus.LOCKED) {
            return 0L;
        }
        long left = snapshot.lockDeadlineEpochMillis() - nowEpochMillis;
        if (left <= 0L) {
            return 0L;
        }
        return (left + 999L) / 1000L;
    }
}
