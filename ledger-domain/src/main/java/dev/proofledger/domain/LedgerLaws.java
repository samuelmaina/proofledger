package dev.proofledger.domain;

/**
 * Core balance arithmetic and its JML contracts.
 *
 * Proofs are for code correctness only. OpenJML checks these contracts over
 * integer minor units. Money is never floating point: 2.25 major units is
 * 225 minor units.
 */
public final class LedgerLaws {
    public static final long MAX_BALANCE = 1_000_000_000_000L;
    public static final long MAX_AMOUNT = 1_000_000_000_000L;

    private LedgerLaws() {
    }

    //@ requires balance >= 0 && balance <= MAX_BALANCE;
    //@ requires amount > 0 && amount <= MAX_AMOUNT;
    //@ requires balance + amount <= MAX_BALANCE;
    //@ ensures \result == \old(balance) + amount;
    //@ ensures \result >= 0 && \result <= MAX_BALANCE;
    public static long debit(long balance, long amount) {
        if (balance < 0 || balance > MAX_BALANCE) {
            throw new IllegalArgumentException("balance is out of range");
        }
        if (amount <= 0 || amount > MAX_AMOUNT) {
            throw new IllegalArgumentException("amount is out of range");
        }
        if (balance + amount > MAX_BALANCE) {
            throw new IllegalArgumentException("balance limit exceeded");
        }
        return balance + amount;
    }

    //@ requires balance >= 0 && balance <= MAX_BALANCE;
    //@ requires amount > 0 && amount <= MAX_AMOUNT;
    //@ requires balance >= amount;
    //@ ensures \result == \old(balance) - amount;
    //@ ensures \result >= 0;
    public static long credit(long balance, long amount) {
        if (balance < 0 || balance > MAX_BALANCE) {
            throw new IllegalArgumentException("balance is out of range");
        }
        if (amount <= 0 || amount > MAX_AMOUNT) {
            throw new IllegalArgumentException("amount is out of range");
        }
        if (balance < amount) {
            throw new IllegalArgumentException("insufficient balance");
        }
        return balance - amount;
    }

    //@ requires source >= 0 && source <= MAX_BALANCE;
    //@ requires destination >= 0 && destination <= MAX_BALANCE;
    //@ requires amount > 0 && amount <= MAX_AMOUNT;
    //@ requires source >= amount;
    //@ requires destination + amount <= MAX_BALANCE;
    //@ requires source + destination + amount <= MAX_BALANCE * 2;
    //@ ensures \result == true;
    public static boolean conservation(long source, long destination, long amount) {
        long sourceAfter = credit(source, amount);
        long destinationAfter = debit(destination, amount);
        return sourceAfter + destinationAfter == source + destination;
    }
}
