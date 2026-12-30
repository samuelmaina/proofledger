package dev.proofledger.app.exception;

public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException() {
        super("idempotency key was reused with a different request");
    }
}
