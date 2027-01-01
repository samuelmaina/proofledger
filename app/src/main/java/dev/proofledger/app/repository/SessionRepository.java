package dev.proofledger.app.repository;

import dev.proofledger.app.auth.AuthTokens;
import dev.proofledger.app.auth.AuthUser;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

@Repository
public class SessionRepository {
    private final JdbcClient jdbc;

    public SessionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(String jti, long userId, Instant createdAt, Instant expiresAt) {
        jdbc.sql("insert into auth_sessions (jti_hash, user_id, created_at, expires_at) values (?,?,?,?)")
                .params(AuthTokens.sha256(jti), userId, Timestamp.from(createdAt), Timestamp.from(expiresAt))
                .update();
    }

    public Optional<AuthUser> findUserByJti(String jti, Instant now) {
        return jdbc.sql("""
                        select u.id, u.username, u.role, u.enabled, u.created_at
                        from auth_sessions s
                        join users u on u.id = s.user_id
                        where s.jti_hash = ? and s.expires_at > ? and u.enabled = true
                        """)
                .params(AuthTokens.sha256(jti), Timestamp.from(now))
                .query((rs, rowNum) -> new AuthUser(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("role"),
                        rs.getBoolean("enabled"),
                        rs.getTimestamp("created_at").toInstant()))
                .optional();
    }

    public int deleteByJti(String jti) {
        return jdbc.sql("delete from auth_sessions where jti_hash = ?")
                .param(AuthTokens.sha256(jti))
                .update();
    }

    public int deleteExpired(Instant now) {
        return jdbc.sql("delete from auth_sessions where expires_at <= ?")
                .param(Timestamp.from(now))
                .update();
    }
}
