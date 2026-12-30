package dev.proofledger.app.exception;

public class BalanceLimitException extends RuntimeException {
    public BalanceLimitException() {
        super("destination balance limit exceeded");
    }
}
