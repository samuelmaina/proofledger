package dev.proofledger.app.exception;

public class UserConflictException extends RuntimeException {
    public UserConflictException() {
        super("username already exists");
    }
}
