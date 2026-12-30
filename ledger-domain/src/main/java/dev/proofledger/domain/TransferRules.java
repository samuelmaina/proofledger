package dev.proofledger.domain;

public final class TransferRules {
    private TransferRules() {
    }

    public static TransferPlan plan(long sourceAccountId, long destinationAccountId,
                                    String sourceCurrency, String destinationCurrency,
                                    long amountMinor) {
        if (sourceAccountId <= 0 || destinationAccountId <= 0) {
            throw new IllegalArgumentException("account ids must be positive");
        }
        if (sourceAccountId == destinationAccountId) {
            throw new IllegalArgumentException("source and destination must differ");
        }
        if (amountMinor <= 0 || amountMinor > LedgerLaws.MAX_AMOUNT) {
            throw new IllegalArgumentException("amount is out of range");
        }
        if (sourceCurrency == null || destinationCurrency == null
                || !sourceCurrency.equals(destinationCurrency)) {
            throw new IllegalArgumentException("source and destination must use the same currency");
        }
        String currency = sourceCurrency;
        LedgerEntry debit = new LedgerEntry(destinationAccountId, Direction.DEBIT, amountMinor, currency);
        LedgerEntry credit = new LedgerEntry(sourceAccountId, Direction.CREDIT, amountMinor, currency);
        return new TransferPlan(sourceAccountId, destinationAccountId, currency, amountMinor,
                java.util.List.of(debit, credit));
    }
}
