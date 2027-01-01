package dev.proofledger.app.dto;

import java.time.Instant;
import java.util.List;

public record TransferResponse(long id, long sourceAccountId, long destinationAccountId,
                              String currency, long amountMinor, Instant createdAt,
                              boolean replayed, List<PostingResponse> postings) {
}
