package dev.proofledger.domain;

import java.util.List;

public record TransferPlan(long sourceAccountId, long destinationAccountId, String currency,
                           long amountMinor, List<LedgerEntry> entries) {
    public TransferPlan {
        if (sourceAccountId <= 0 || destinationAccountId <= 0) {
            throw new IllegalArgumentException("account ids must be positive");
        }
        if (sourceAccountId == destinationAccountId) {
            throw new IllegalArgumentException("source and destination must differ");
        }
        if (amountMinor <= 0 || amountMinor > LedgerLaws.MAX_AMOUNT) {
            throw new IllegalArgumentException("amount is out of range");
        }
        if (currency == null || currency.length() != 3 || !currency.equals(currency.toUpperCase())) {
            throw new IllegalArgumentException("currency must be a 3-letter uppercase code");
        }
        if (entries == null || entries.size() != 2) {
            throw new IllegalArgumentException("a transfer needs exactly two entries");
        }
        entries = List.copyOf(entries);
    }
}
