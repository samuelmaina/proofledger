package dev.proofledger.app.dto;

import java.time.Instant;

public record TransferSummaryResponse(long id, long sourceAccountId, long destinationAccountId,
                                     String currency, long amountMinor, Instant createdAt) {
}
