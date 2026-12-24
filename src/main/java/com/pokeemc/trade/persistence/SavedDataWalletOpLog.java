package com.pokeemc.trade.persistence;

import com.pokeemc.trade.asset.WalletOpLog;

import java.util.Objects;

/** 把钱包幂等键持久化到 {@link TradeSavedData}，重启后仍能识别已扣/已入账操作。 */
public final class SavedDataWalletOpLog implements WalletOpLog {

    private final TradeSavedData data;

    public SavedDataWalletOpLog(TradeSavedData data) {
        this.data = Objects.requireNonNull(data, "data");
    }

    @Override
    public boolean alreadyApplied(String operationId) {
        return data.walletOpApplied(operationId);
    }

    @Override
    public void markApplied(String operationId) {
        data.markWalletOp(operationId);
    }
}
