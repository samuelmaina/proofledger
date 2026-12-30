package dev.proofledger.app.service;

import dev.proofledger.app.config.CurrencyCatalog;
import dev.proofledger.app.dto.AccountResponse;
import dev.proofledger.app.dto.CreateAccountRequest;
import dev.proofledger.app.dto.CreateTransferRequest;
import dev.proofledger.app.dto.IntegrityResponse;
import dev.proofledger.app.dto.PostingResponse;
import dev.proofledger.app.dto.TransferResponse;
import dev.proofledger.app.dto.TransferSummaryResponse;
import dev.proofledger.app.exception.BalanceLimitException;
import dev.proofledger.app.exception.IdempotencyConflictException;
import dev.proofledger.app.exception.InsufficientFundsException;
import dev.proofledger.app.exception.NotFoundException;
import dev.proofledger.app.exception.TransferValidationException;
import dev.proofledger.app.repository.AccountRepository;
import dev.proofledger.app.repository.TransferRepository;
import dev.proofledger.domain.Direction;
import dev.proofledger.domain.LedgerEntry;
import dev.proofledger.domain.LedgerLimits;
import dev.proofledger.domain.TransferPlan;
import dev.proofledger.domain.TransferRules;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class LedgerService {
    private final CurrencyCatalog catalog;
    private final AccountRepository accountRepository;
    private final TransferRepository transferRepository;
    private final TransactionTemplate readCommittedTransfer;

    public LedgerService(CurrencyCatalog catalog, AccountRepository accountRepository,
                         TransferRepository transferRepository, PlatformTransactionManager transactionManager) {
        this.catalog = catalog;
        this.accountRepository = accountRepository;
        this.transferRepository = transferRepository;
        this.readCommittedTransfer = new TransactionTemplate(transactionManager);
        this.readCommittedTransfer.setReadOnly(true);
        this.readCommittedTransfer.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request) {
        String name = request.name().trim();
        if (name.isEmpty() || name.length() > 80) {
            throw new TransferValidationException("name must be 1 to 80 characters after trim");
        }
        String currency = request.currency() == null ? catalog.defaultCurrency()
                : catalog.requireEnabled(request.currency());
        long opening = request.openingBalanceMinor();
        if (opening < 0 || opening > LedgerLimits.MAX_BALANCE) {
            throw new TransferValidationException("opening balance is out of range");
        }
        var row = accountRepository.insert(name, currency, opening, Instant.now());
        return new AccountResponse(row.id(), row.name(), row.currency(), row.openingBalanceMinor(),
                row.openingBalanceMinor(), row.version(), row.createdAt());
    }

    public AccountResponse getAccount(long id) {
        var row = accountRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("account not found"));
        return new AccountResponse(row.id(), row.name(), row.currency(), row.openingBalanceMinor(),
                accountRepository.derivedBalance(row.id()), row.version(), row.createdAt());
    }

    public List<AccountResponse> listAccounts(Optional<String> currency) {
        Optional<String> normalized = currency.map(c -> catalog.requireEnabled(c));
        return accountRepository.findAll(normalized).stream()
                .map(row -> new AccountResponse(row.id(), row.name(), row.currency(), row.openingBalanceMinor(),
                        accountRepository.derivedBalance(row.id()), row.version(), row.createdAt()))
                .toList();
    }

    @Transactional
    public TransferResponse createTransfer(String idempotencyKey, CreateTransferRequest request) {
        validateKey(idempotencyKey);
        long sourceId = request.sourceAccountId();
        long destinationId = request.destinationAccountId();
        if (sourceId <= 0 || destinationId <= 0) {
            throw new TransferValidationException("account ids must be positive");
        }
        if (sourceId == destinationId) {
            throw new TransferValidationException("source and destination must differ");
        }
        long amount = request.amountMinor();
        if (amount <= 0 || amount > LedgerLimits.MAX_AMOUNT) {
            throw new TransferValidationException("amount is out of range");
        }

        var source = accountRepository.findById(sourceId)
                .orElseThrow(() -> new NotFoundException("source account not found"));
        var destination = accountRepository.findById(destinationId)
                .orElseThrow(() -> new NotFoundException("destination account not found"));
        if (!source.currency().equals(destination.currency())) {
            throw new TransferValidationException("source and destination must use the same currency");
        }
        String currency = catalog.requireEnabled(source.currency());

        long first = Math.min(sourceId, destinationId);
        long second = Math.max(sourceId, destinationId);
        accountRepository.findByIdForUpdate(first);
        accountRepository.findByIdForUpdate(second);

        Optional<TransferRepository.StoredTransfer> existing = transferRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            TransferRepository.StoredTransfer stored = existing.get();
            if (sameRequest(stored, sourceId, destinationId, amount)) {
                return toResponse(stored, true);
            }
            throw new IdempotencyConflictException();
        }

        long sourceBalance = accountRepository.derivedBalance(sourceId);
        long destinationBalance = accountRepository.derivedBalance(destinationId);
        if (sourceBalance < amount) {
            throw new InsufficientFundsException();
        }
        if (destinationBalance + amount > LedgerLimits.MAX_BALANCE) {
            throw new BalanceLimitException();
        }

        TransferPlan plan = TransferRules.plan(sourceId, destinationId, currency, currency, amount);

        try {
            var stored = transferRepository.insert(idempotencyKey, sourceId, destinationId, currency, amount,
                    Instant.now(), plan.entries());
            return toResponse(stored, false);
        } catch (DataIntegrityViolationException ex) {
            TransferRepository.StoredTransfer committed = readCommittedTransfer.execute(status ->
                    transferRepository.findByIdempotencyKey(idempotencyKey).orElse(null));
            if (committed != null && sameRequest(committed, sourceId, destinationId, amount)) {
                return toResponse(committed, true);
            }
            throw new IdempotencyConflictException();
        }
    }

    public List<TransferSummaryResponse> listTransfers() {
        return transferRepository.findAll().stream()
                .map(row -> new TransferSummaryResponse(row.id(), row.sourceAccountId(), row.destinationAccountId(),
                        row.currency(), row.amountMinor(), row.createdAt()))
                .toList();
    }

    public TransferResponse getTransfer(long id) {
        var stored = transferRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("transfer not found"));
        return toResponse(stored, false);
    }

    @Transactional(readOnly = true)
    public IntegrityResponse integrity() {
        List<AccountRepository.AccountRow> accounts = accountRepository.findAll(Optional.empty());
        List<TransferRepository.TransferRow> transfers = transferRepository.findAll();
        List<TransferRepository.EntryRow> entries = transferRepository.allEntries();

        Map<Long, AccountRepository.AccountRow> accountById = new HashMap<>();
        for (var account : accounts) {
            accountById.put(account.id(), account);
        }
        Map<Long, TransferRepository.TransferRow> transferById = new HashMap<>();
        for (var transfer : transfers) {
            transferById.put(transfer.id(), transfer);
        }
        Map<Long, List<TransferRepository.EntryRow>> entriesByTransfer = new HashMap<>();
        for (var entry : entries) {
            entriesByTransfer.computeIfAbsent(entry.transferId(), ignored -> new ArrayList<>()).add(entry);
        }

        Map<Long, Long> derivedBalance = new HashMap<>();
        for (var account : accounts) {
            derivedBalance.put(account.id(), account.openingBalanceMinor());
        }
        for (var entry : entries) {
            if (entry.direction().equals(Direction.DEBIT.name())) {
                derivedBalance.merge(entry.accountId(), entry.amountMinor(), Long::sum);
            } else {
                derivedBalance.merge(entry.accountId(), -entry.amountMinor(), Long::sum);
            }
        }

        List<String> problems = new ArrayList<>();
        for (var account : accounts) {
            long balance = derivedBalance.getOrDefault(account.id(), account.openingBalanceMinor());
            if (balance < 0 || balance > LedgerLimits.MAX_BALANCE) {
                problems.add("account " + account.id() + " has invalid derived balance");
            }
            if (account.openingBalanceMinor() < 0 || account.openingBalanceMinor() > LedgerLimits.MAX_BALANCE) {
                problems.add("account " + account.id() + " has invalid opening balance");
            }
        }

        for (var transfer : transfers) {
            var source = accountById.get(transfer.sourceAccountId());
            var destination = accountById.get(transfer.destinationAccountId());
            if (source == null || destination == null) {
                problems.add("transfer " + transfer.id() + " references a missing account");
                continue;
            }
            if (source.id() == destination.id()) {
                problems.add("transfer " + transfer.id() + " uses the same account");
            }
            if (!source.currency().equals(destination.currency())
                    || !source.currency().equals(transfer.currency())) {
                problems.add("transfer " + transfer.id() + " is cross-currency");
            }
            if (!catalog.isEnabled(transfer.currency())) {
                problems.add("transfer " + transfer.id() + " uses a disabled currency");
            }
            if (transfer.amountMinor() <= 0 || transfer.amountMinor() > LedgerLimits.MAX_AMOUNT) {
                problems.add("transfer " + transfer.id() + " has an invalid amount");
            }
            List<TransferRepository.EntryRow> transferEntries = entriesByTransfer.getOrDefault(transfer.id(), List.of());
            if (transferEntries.size() != 2) {
                problems.add("transfer " + transfer.id() + " must have exactly two ledger entries");
                continue;
            }
            boolean hasDebit = false;
            boolean hasCredit = false;
            for (var entry : transferEntries) {
                if (!entry.currency().equals(transfer.currency())) {
                    problems.add("transfer " + transfer.id() + " has an entry with the wrong currency");
                }
                if (entry.amountMinor() != transfer.amountMinor()) {
                    problems.add("transfer " + transfer.id() + " has an entry with the wrong amount");
                }
                if (entry.accountId() == transfer.destinationAccountId() && entry.direction().equals(Direction.DEBIT.name())) {
                    hasDebit = true;
                } else if (entry.accountId() == transfer.sourceAccountId() && entry.direction().equals(Direction.CREDIT.name())) {
                    hasCredit = true;
                } else {
                    problems.add("transfer " + transfer.id() + " has an invalid ledger entry");
                }
            }
            if (!hasDebit || !hasCredit) {
                problems.add("transfer " + transfer.id() + " is missing its debit or credit entry");
            }
        }

        for (var entry : entries) {
            if (!accountById.containsKey(entry.accountId())) {
                problems.add("ledger entry " + entry.id() + " references a missing account");
            }
            if (!transferById.containsKey(entry.transferId())) {
                problems.add("ledger entry " + entry.id() + " references a missing transfer");
            }
            if (!entry.direction().equals(Direction.DEBIT.name()) && !entry.direction().equals(Direction.CREDIT.name())) {
                problems.add("ledger entry " + entry.id() + " has an invalid direction");
            }
            if (entry.amountMinor() <= 0 || entry.amountMinor() > LedgerLimits.MAX_AMOUNT) {
                problems.add("ledger entry " + entry.id() + " has an invalid amount");
            }
        }

        Map<String, Long> totalOpening = new HashMap<>();
        Map<String, Long> totalBalance = new HashMap<>();
        for (var account : accounts) {
            totalOpening.merge(account.currency(), account.openingBalanceMinor(), Long::sum);
            totalBalance.merge(account.currency(), derivedBalance.getOrDefault(account.id(), 0L), Long::sum);
        }
        for (var currency : totalOpening.keySet()) {
            if (!totalOpening.get(currency).equals(totalBalance.getOrDefault(currency, 0L))) {
                problems.add("currency " + currency + " totals do not reconcile");
            }
        }

        List<IntegrityResponse.CurrencyTotal> totals = totalOpening.keySet().stream()
                .sorted()
                .map(currency -> new IntegrityResponse.CurrencyTotal(
                        currency, totalOpening.get(currency), totalBalance.getOrDefault(currency, 0L)))
                .toList();

        return new IntegrityResponse(problems.isEmpty(), totals, accounts.size(), transfers.size(), problems);
    }

    private void validateKey(String key) {
        if (key == null || key.isBlank() || key.length() > 80 || key.chars().anyMatch(Character::isWhitespace)) {
            throw new TransferValidationException("Idempotency-Key must be 1 to 80 visible characters");
        }
    }

    private boolean sameRequest(TransferRepository.StoredTransfer stored, long sourceId, long destinationId, long amount) {
        TransferRepository.TransferRow row = stored.transfer();
        return row.sourceAccountId() == sourceId
                && row.destinationAccountId() == destinationId
                && row.amountMinor() == amount;
    }

    private TransferResponse toResponse(TransferRepository.StoredTransfer stored, boolean replayed) {
        TransferRepository.TransferRow row = stored.transfer();
        List<PostingResponse> postings = stored.entries().stream()
                .map(entry -> new PostingResponse(entry.accountId(), entry.direction(), entry.amountMinor()))
                .toList();
        return new TransferResponse(row.id(), row.sourceAccountId(), row.destinationAccountId(), row.currency(),
                row.amountMinor(), row.createdAt(), replayed, postings);
    }
}
