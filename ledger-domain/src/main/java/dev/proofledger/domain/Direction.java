package dev.proofledger.domain;

public enum Direction {
    DEBIT, CREDIT;

    public String value() {
        return name();
    }
}
