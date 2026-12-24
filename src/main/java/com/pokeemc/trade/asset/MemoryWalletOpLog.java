package com.pokeemc.trade.asset;

import java.util.LinkedHashSet;
import java.util.Set;

/** JVM 测试用内存幂等账本。 */
public final class MemoryWalletOpLog implements WalletOpLog {

    private final Set<String> applied = new LinkedHashSet<>();

    @Override
    public boolean alreadyApplied(String operationId) {
        return operationId != null && applied.contains(operationId);
    }

    @Override
    public void markApplied(String operationId) {
        if (operationId != null && !operationId.isBlank()) {
            applied.add(operationId);
        }
    }
}
