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

    /** 报价和交付偏好只能在 OPEN 时改；锁定后按钮必须关掉，避免发出会被拒绝的包。 */
    public static boolean offerEnabled(TradeSnapshotPacket snapshot) {
        return snapshot != null && snapshot.status() == TradeStatus.OPEN;
    }

    public static boolean preferenceEnabled(TradeSnapshotPacket snapshot) {
        return offerEnabled(snapshot);
    }

    public static boolean inboxClaimEnabled(int pendingLines) {
        return pendingLines > 0;
    }

    public static String feeLine(TradeSnapshotPacket snapshot) {
        if (snapshot == null || snapshot.feeQuote() == null) {
            return "";
        }
        var quote = snapshot.feeQuote();
        if (quote.leftPkmFee() <= 0 && quote.rightPkmFee() <= 0) {
            return "";
        }
        return "手续费 左 " + quote.leftPkmFee() + " / 右 " + quote.rightPkmFee() + " PKM";
    }

    public static String closeTitle(byte reason) {
        if (reason == com.pokeemc.trade.network.TradeClosedPacket.REASON_COMPLETED) {
            return "交易已成交";
        }
        if (reason == com.pokeemc.trade.network.TradeClosedPacket.REASON_CANCELLED) {
            return "交易已取消";
        }
        return "交易已结束";
    }

    public static String closeHintKey(byte reason) {
        if (reason == com.pokeemc.trade.network.TradeClosedPacket.REASON_COMPLETED) {
            return "poketrade.trade.closed.completed";
        }
        if (reason == com.pokeemc.trade.network.TradeClosedPacket.REASON_CANCELLED) {
            return "poketrade.trade.closed.cancelled";
        }
        return "poketrade.trade.closed.hint";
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
