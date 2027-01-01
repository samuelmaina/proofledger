package dev.proofledger.app.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank @Pattern(regexp = "[a-z0-9._-]{3,40}") String username,
        @NotBlank @Size(min = 12, max = 128) String password,
        @NotBlank @Pattern(regexp = "ADMIN|USER") String role) {
}
