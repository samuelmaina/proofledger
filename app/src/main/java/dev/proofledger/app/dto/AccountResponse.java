package dev.proofledger.app.dto;

import java.time.Instant;

public record AccountResponse(long id, String name, String currency, long openingBalanceMinor,
                             long balanceMinor, long version, Instant createdAt) {
}
