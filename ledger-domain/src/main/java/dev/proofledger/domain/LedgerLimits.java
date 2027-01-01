package dev.proofledger.domain;

public final class LedgerLimits {
    public static final long MAX_BALANCE = LedgerLaws.MAX_BALANCE;
    public static final long MAX_AMOUNT = LedgerLaws.MAX_AMOUNT;

    private LedgerLimits() {
    }
}
