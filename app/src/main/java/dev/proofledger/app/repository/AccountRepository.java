package dev.proofledger.app.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class AccountRepository {
    private final JdbcClient jdbc;

    public AccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public AccountRow insert(String name, String currency, long openingBalanceMinor, Instant createdAt) {
        var keyHolder = new GeneratedKeyHolder();
        jdbc.sql("""
                insert into accounts (name, currency, opening_balance_minor, created_at, version)
                values (?, ?, ?, ?, 0)
                """)
                .params(name, currency, openingBalanceMinor, java.sql.Timestamp.from(createdAt))
                .update(keyHolder, "id");
        long id = keyHolder.getKey().longValue();
        return new AccountRow(id, name, currency, openingBalanceMinor, createdAt, 0L);
    }

    public Optional<AccountRow> findById(long id) {
        return jdbc.sql("select id, name, currency, opening_balance_minor, created_at, version from accounts where id = ?")
                .param(id)
                .query((rs, rowNum) -> new AccountRow(
                        rs.getLong("id"), rs.getString("name"), rs.getString("currency"),
                        rs.getLong("opening_balance_minor"), rs.getTimestamp("created_at").toInstant(),
                        rs.getLong("version")))
                .optional();
    }

    public Optional<AccountRow> findByIdForUpdate(long id) {
        return jdbc.sql("select id, name, currency, opening_balance_minor, created_at, version from accounts where id = ? for update")
                .param(id)
                .query((rs, rowNum) -> new AccountRow(
                        rs.getLong("id"), rs.getString("name"), rs.getString("currency"),
                        rs.getLong("opening_balance_minor"), rs.getTimestamp("created_at").toInstant(),
                        rs.getLong("version")))
                .optional();
    }

    public List<AccountRow> findAll(Optional<String> currency) {
        if (currency.isPresent()) {
            return jdbc.sql("select id, name, currency, opening_balance_minor, created_at, version from accounts where currency = ? order by id")
                    .param(currency.get())
                    .query((rs, rowNum) -> new AccountRow(
                            rs.getLong("id"), rs.getString("name"), rs.getString("currency"),
                            rs.getLong("opening_balance_minor"), rs.getTimestamp("created_at").toInstant(),
                            rs.getLong("version")))
                    .list();
        }
        return jdbc.sql("select id, name, currency, opening_balance_minor, created_at, version from accounts order by id")
                .query((rs, rowNum) -> new AccountRow(
                        rs.getLong("id"), rs.getString("name"), rs.getString("currency"),
                        rs.getLong("opening_balance_minor"), rs.getTimestamp("created_at").toInstant(),
                        rs.getLong("version")))
                .list();
    }

    public long derivedBalance(long accountId) {
        AccountRow account = findById(accountId).orElseThrow();
        long balance = account.openingBalanceMinor();
        balance += jdbc.sql("select coalesce(sum(amount_minor), 0) from ledger_entries where account_id = ? and direction = 'DEBIT'")
                .param(accountId)
                .query(Long.class)
                .single();
        balance -= jdbc.sql("select coalesce(sum(amount_minor), 0) from ledger_entries where account_id = ? and direction = 'CREDIT'")
                .param(accountId)
                .query(Long.class)
                .single();
        return balance;
    }

    public record AccountRow(long id, String name, String currency, long openingBalanceMinor,
                             Instant createdAt, long version) {
    }
}
