package dev.proofledger.domain;

public record LedgerEntry(long accountId, Direction direction, long amountMinor, String currency) {
    public LedgerEntry {
        if (accountId <= 0) {
            throw new IllegalArgumentException("account id must be positive");
        }
        if (amountMinor <= 0 || amountMinor > LedgerLaws.MAX_AMOUNT) {
            throw new IllegalArgumentException("amount is out of range");
        }
        if (currency == null || currency.length() != 3 || !currency.equals(currency.toUpperCase())) {
            throw new IllegalArgumentException("currency must be a 3-letter uppercase code");
        }
    }
}
