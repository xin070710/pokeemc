package com.pokeemc.trade.asset;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdempotentWalletAccountTest {

    @Test
    void repeatedDebitWithSameOperationIdDoesNotDoubleCharge() {
        Fake raw = new Fake(100);
        IdempotentWalletAccount account = new IdempotentWalletAccount(raw, new MemoryWalletOpLog());

        assertTrue(account.debit("op-1", 30));
        assertTrue(account.debit("op-1", 30));
        assertEquals(70, account.balance());
        assertTrue(account.supportsIdempotency());
    }

    @Test
    void repeatedCreditWithSameOperationIdDoesNotDuplicate() {
        Fake raw = new Fake(10);
        IdempotentWalletAccount account = new IdempotentWalletAccount(raw, new MemoryWalletOpLog());

        assertTrue(account.credit("credit-1", 5));
        assertTrue(account.credit("credit-1", 5));
        assertEquals(15, account.balance());
    }

    @Test
    void failedDebitIsNotMarkedApplied() {
        Fake raw = new Fake(10);
        IdempotentWalletAccount account = new IdempotentWalletAccount(raw, new MemoryWalletOpLog());

        assertFalse(account.debit("op-fail", 30));
        assertEquals(10, account.balance());
        assertTrue(account.debit("op-fail", 5));
        assertEquals(5, account.balance());
    }

    private static final class Fake implements WalletAccount {
        private long balance;

        private Fake(long balance) {
            this.balance = balance;
        }

        @Override
        public long balance() {
            return balance;
        }

        @Override
        public boolean debit(long amount) {
            if (balance < amount) {
                return false;
            }
            balance -= amount;
            return true;
        }

        @Override
        public boolean credit(long amount) {
            balance += amount;
            return true;
        }

        @Override
        public boolean supportsIdempotency() {
            return false;
        }
    }
}
