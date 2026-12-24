package com.pokeemc.trade.asset;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** 为端口返回的每个账户套上 {@link IdempotentWalletAccount}。 */
public final class IdempotentWalletPort implements WalletPort {

    private final WalletPort delegate;
    private final WalletOpLog log;

    public IdempotentWalletPort(WalletPort delegate, WalletOpLog log) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.log = Objects.requireNonNull(log, "log");
    }

    public static WalletPort wrap(WalletPort delegate, WalletOpLog log) {
        if (delegate instanceof IdempotentWalletPort) {
            return delegate;
        }
        return new IdempotentWalletPort(delegate, log);
    }

    @Override
    public Optional<WalletAccount> find(UUID playerId) {
        return delegate.find(playerId).map(account ->
                account.supportsIdempotency() && account instanceof IdempotentWalletAccount
                        ? account
                        : new IdempotentWalletAccount(account, log));
    }
}
