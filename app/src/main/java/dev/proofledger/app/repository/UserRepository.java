package dev.proofledger.app.repository;

import dev.proofledger.app.auth.AuthUser;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class UserRepository {
    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AuthUser> findByUsername(String username) {
        return jdbc.sql("select id, username, role, enabled, created_at from users where username = ?")
                .param(username)
                .query((rs, rowNum) -> new AuthUser(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("role"),
                        rs.getBoolean("enabled"),
                        rs.getTimestamp("created_at").toInstant()))
                .optional();
    }

    public Optional<String> findPasswordHash(String username) {
        return jdbc.sql("select password_hash from users where username = ?")
                .param(username)
                .query(String.class)
                .optional();
    }

    public Optional<AuthUser> findById(long id) {
        return jdbc.sql("select id, username, role, enabled, created_at from users where id = ?")
                .param(id)
                .query((rs, rowNum) -> new AuthUser(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("role"),
                        rs.getBoolean("enabled"),
                        rs.getTimestamp("created_at").toInstant()))
                .optional();
    }

    public List<AuthUser> findAll() {
        return jdbc.sql("select id, username, role, enabled, created_at from users order by id")
                .query((rs, rowNum) -> new AuthUser(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("role"),
                        rs.getBoolean("enabled"),
                        rs.getTimestamp("created_at").toInstant()))
                .list();
    }

    public AuthUser insert(String username, String passwordHash, String role, Instant now) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("insert into users (username, password_hash, role, enabled, created_at) values (?,?,?,true,?)")
                .params(username, passwordHash, role, Timestamp.from(now))
                .update(keys, "id");
        long id = keys.getKey().longValue();
        return findById(id).orElseThrow(() -> new IllegalStateException("inserted user not found"));
    }
}
