package dev.proofledger.app.dto;

import dev.proofledger.app.auth.AuthUser;

import java.time.Instant;

public record UserResponse(long id, String username, String role, boolean enabled, Instant createdAt) {
    public static UserResponse from(AuthUser user) {
        return new UserResponse(user.id(), user.username(), user.role(), user.enabled(), user.createdAt());
    }
}
