package com.pokeemc.trade.asset;

/**
 * 钱包幂等账本：记录已经成功应用到后端的 operation id。
 * 用于把不支持幂等键的 Pixelmon BankAccount 包装成可安全重试的账户。
 */
public interface WalletOpLog {

    boolean alreadyApplied(String operationId);

    void markApplied(String operationId);
}
