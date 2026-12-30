package dev.proofledger.app.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateAccountRequest(
        @NotBlank @Size(min = 1, max = 80) String name,
        @Pattern(regexp = "[A-Z]{3}") String currency,
        @Min(0) @Max(1_000_000_000_000L) long openingBalanceMinor
) {
}
