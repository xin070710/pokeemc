package com.pokeemc.trade.client;

import com.pokeemc.trade.model.TradeStatus;
import com.pokeemc.trade.network.TradeSnapshotPacket;

/**
 * 同一 revision 的快照只能向前走。确认和锁定不推进 revision，
 * 延迟到达的旧 OPEN 快照不能把已经锁定的界面打回去。
 */
public final class TradeSnapshotProgress {

    private TradeSnapshotProgress() {
    }

    public static boolean accepts(TradeSnapshotPacket current, TradeSnapshotPacket incoming) {
        if (incoming == null) {
            return false;
        }
        if (current == null) {
            return true;
        }
        if (!incoming.tradeId().equals(current.tradeId())) {
            return true;
        }
        if (incoming.revision() < current.revision()) {
            return false;
        }
        if (incoming.revision() > current.revision()) {
            return true;
        }
        if (incoming.equals(current)) {
            return false;
        }
        return progress(incoming) >= progress(current);
    }

    static int progress(TradeSnapshotPacket packet) {
        return statusRank(packet.status()) * 4
                + (packet.selfConfirmed() ? 1 : 0)
                + (packet.otherConfirmed() ? 2 : 0);
    }

    private static int statusRank(TradeStatus status) {
        return switch (status) {
            case INVITED -> 0;
            case OPEN -> 1;
            case LOCKED -> 2;
            case COMMITTING -> 3;
            case COMMITTED -> 4;
            case DELIVERING -> 5;
            case COMPLETED -> 6;
            case CANCELLING -> 7;
            case CANCELLED -> 8;
            case FAILED_REQUIRES_ADMIN -> 9;
        };
    }
}
