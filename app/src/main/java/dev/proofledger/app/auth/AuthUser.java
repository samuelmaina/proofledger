package dev.proofledger.app.auth;

import java.time.Instant;

public record AuthUser(long id, String username, String role, boolean enabled, Instant createdAt) {
}
