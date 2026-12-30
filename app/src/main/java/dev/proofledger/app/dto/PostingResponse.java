package dev.proofledger.app.dto;

public record PostingResponse(long accountId, String direction, long amountMinor) {
}
