package com.pokeemc.trade.asset;

import java.util.Objects;

/**
 * 把任意钱包包装成按 operation id 幂等的账户。
 * 同一键的重复借记/贷记直接成功，不再改余额，避免崩溃重试造成复制或双扣。
 */
public final class IdempotentWalletAccount implements WalletAccount {

    private final WalletAccount delegate;
    private final WalletOpLog log;

    public IdempotentWalletAccount(WalletAccount delegate, WalletOpLog log) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.log = Objects.requireNonNull(log, "log");
    }

    @Override
    public long balance() {
        return delegate.balance();
    }

    @Override
    public boolean debit(long amount) {
        return delegate.debit(amount);
    }

    @Override
    public boolean debit(String operationId, long amount) {
        if (operationId == null || operationId.isBlank()) {
            return false;
        }
        if (log.alreadyApplied(operationId)) {
            return true;
        }
        if (!delegate.debit(amount)) {
            return false;
        }
        log.markApplied(operationId);
        return true;
    }

    @Override
    public boolean credit(long amount) {
        return delegate.credit(amount);
    }

    @Override
    public boolean credit(String operationId, long amount) {
        if (operationId == null || operationId.isBlank()) {
            return false;
        }
        if (log.alreadyApplied(operationId)) {
            return true;
        }
        if (!delegate.credit(amount)) {
            return false;
        }
        log.markApplied(operationId);
        return true;
    }

    @Override
    public boolean supportsIdempotency() {
        return true;
    }
}
