package dev.proofledger.app.repository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class TransferRepository {
    private final JdbcClient jdbc;

    public TransferRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record TransferRow(long id, String idempotencyKey, long sourceAccountId, long destinationAccountId,
                              String currency, long amountMinor, Instant createdAt) {
    }

    public record EntryRow(long id, long transferId, long accountId, String direction, long amountMinor,
                           String currency, Instant createdAt) {
    }

    public record StoredTransfer(TransferRow transfer, List<EntryRow> entries) {
    }

    public Optional<StoredTransfer> findByIdempotencyKey(String key) {
        Optional<TransferRow> transfer = jdbc.sql("""
                select id, idempotency_key, source_account_id, destination_account_id, currency, amount_minor, created_at
                from transfers where idempotency_key = ?
                """)
                .param(key)
                .query((rs, rowNum) -> new TransferRow(
                        rs.getLong("id"), rs.getString("idempotency_key"), rs.getLong("source_account_id"),
                        rs.getLong("destination_account_id"), rs.getString("currency"),
                        rs.getLong("amount_minor"), rs.getTimestamp("created_at").toInstant()))
                .optional();
        if (transfer.isEmpty()) {
            return Optional.empty();
        }
        List<EntryRow> entries = entriesByTransfer(transfer.get().id());
        return Optional.of(new StoredTransfer(transfer.get(), entries));
    }

    public Optional<StoredTransfer> findById(long id) {
        Optional<TransferRow> transfer = jdbc.sql("""
                select id, idempotency_key, source_account_id, destination_account_id, currency, amount_minor, created_at
                from transfers where id = ?
                """)
                .param(id)
                .query((rs, rowNum) -> new TransferRow(
                        rs.getLong("id"), rs.getString("idempotency_key"), rs.getLong("source_account_id"),
                        rs.getLong("destination_account_id"), rs.getString("currency"),
                        rs.getLong("amount_minor"), rs.getTimestamp("created_at").toInstant()))
                .optional();
        if (transfer.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new StoredTransfer(transfer.get(), entriesByTransfer(id)));
    }

    public List<TransferRow> findAll() {
        return jdbc.sql("""
                select id, idempotency_key, source_account_id, destination_account_id, currency, amount_minor, created_at
                from transfers order by id desc
                """)
                .query((rs, rowNum) -> new TransferRow(
                        rs.getLong("id"), rs.getString("idempotency_key"), rs.getLong("source_account_id"),
                        rs.getLong("destination_account_id"), rs.getString("currency"),
                        rs.getLong("amount_minor"), rs.getTimestamp("created_at").toInstant()))
                .list();
    }

    public StoredTransfer insert(String idempotencyKey, long sourceAccountId, long destinationAccountId,
                                 String currency, long amountMinor, Instant createdAt,
                                 List<dev.proofledger.domain.LedgerEntry> entries) {
        var keyHolder = new GeneratedKeyHolder();
        jdbc.sql("""
                insert into transfers (idempotency_key, source_account_id, destination_account_id, currency, amount_minor, created_at)
                values (?, ?, ?, ?, ?, ?)
                """)
                .params(idempotencyKey, sourceAccountId, destinationAccountId, currency, amountMinor,
                        java.sql.Timestamp.from(createdAt))
                .update(keyHolder, "id");
        long transferId = keyHolder.getKey().longValue();
        for (dev.proofledger.domain.LedgerEntry entry : entries) {
            jdbc.sql("""
                    insert into ledger_entries (transfer_id, account_id, direction, amount_minor, currency, created_at)
                    values (?, ?, ?, ?, ?, ?)
                    """)
                    .params(transferId, entry.accountId(), entry.direction().name(), entry.amountMinor(),
                            entry.currency(), java.sql.Timestamp.from(createdAt))
                    .update();
        }
        TransferRow row = new TransferRow(transferId, idempotencyKey, sourceAccountId, destinationAccountId,
                currency, amountMinor, createdAt);
        return new StoredTransfer(row, entriesByTransfer(transferId));
    }

    public List<EntryRow> entriesByTransfer(long transferId) {
        return jdbc.sql("""
                select id, transfer_id, account_id, direction, amount_minor, currency, created_at
                from ledger_entries where transfer_id = ? order by id
                """)
                .param(transferId)
                .query((rs, rowNum) -> new EntryRow(
                        rs.getLong("id"), rs.getLong("transfer_id"), rs.getLong("account_id"),
                        rs.getString("direction"), rs.getLong("amount_minor"), rs.getString("currency"),
                        rs.getTimestamp("created_at").toInstant()))
                .list();
    }

    public List<EntryRow> allEntries() {
        return jdbc.sql("""
                select id, transfer_id, account_id, direction, amount_minor, currency, created_at
                from ledger_entries order by id
                """)
                .query((rs, rowNum) -> new EntryRow(
                        rs.getLong("id"), rs.getLong("transfer_id"), rs.getLong("account_id"),
                        rs.getString("direction"), rs.getLong("amount_minor"), rs.getString("currency"),
                        rs.getTimestamp("created_at").toInstant()))
                .list();
    }

    public long countTransfers() {
        return jdbc.sql("select count(*) from transfers").query(Long.class).single();
    }

    public long countEntries() {
        return jdbc.sql("select count(*) from ledger_entries").query(Long.class).single();
    }
}
