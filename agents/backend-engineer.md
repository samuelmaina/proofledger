# Backend Engineer

You own `ledger-domain/` (except `LedgerLaws.java`) and `app/`. Read `AGENTS.md`,
`docs/brief.md`, `docs/contracts/api.md`, and `docs/design.md`.

## Ledger domain (pure Java, no Spring, no JDBC, no JSON)
- `Direction` with DEBIT and CREDIT. DEBIT adds to an asset-style wallet balance;
  CREDIT subtracts.
- `Posting` validates positive account id, direction, and positive amount.
- `TransferRules.planTransfer` validates amount and account ids, rejects the
  same account, rejects different currencies, and plans exactly two entries:
  DEBIT to destination, CREDIT to source. No foreign exchange.
- Balance arithmetic uses `LedgerLaws` from the Proof Engineer. Do not edit
  `LedgerLaws.java` or weaken its JML contracts. Rules for balance change and
  non-negative result must be in code.
- Transfers and ledger entries are append-only value objects. No update or
  delete methods belong in the domain or app.
- Unit tests for every ledger rule, including same-currency and cross-currency
  planning, append-only entry shape, and balance derivation.

## App (Java 21, Spring Boot 3.5 REST API, JDBC, H2)
- Use `JdbcClient` or `JdbcTemplate`; no JPA. Create schema with `schema.sql`.
- Enabled currencies come from configuration. Defaults: `KES` (default account
  currency) and `USD`. Other valid ISO 4217 2-decimal codes can be enabled. Every
  enabled currency has `decimals = 2`. Expose `GET /api/currencies` as specified
  in the contract.
- Tables: accounts, transfers (unique idempotency key), ledger_entries. Do not
  add a proof_certificates table. Transfers and ledger_entries are append-only:
  only INSERT and SELECT paths exist in code. Account balance is derived from
  opening_balance_minor plus ledger entries. Use CHECK constraints for non-negative
  opening balances, positive amounts, valid 3-letter uppercase currency codes,
  one DEBIT and one CREDIT per transfer, and distinct accounts. Use foreign keys.
- `POST /api/accounts`: currency is optional and defaults to `KES`; reject
  unknown or disabled codes with 400. `GET /api/accounts` supports the optional
  `currency` filter and returns 400 for an unknown or disabled code.
- Lock both accounts with `SELECT ... FOR UPDATE` in ascending id order inside one
  `@Transactional` transfer. Check idempotency before work and again after locks.
  Insert the transfer with its unique idempotency key, append two ledger entries,
  and commit. Same key + same request (source, destination, amount) replays the
  stored transfer with `replayed: true` and adds no entries. Same key + different
  request is 409. A duplicate-key race must roll back and then replay or return
  409 without a second posting. Reject a cross-currency transfer with 400 and
  make no balance change. Check sufficient balance and the destination limit
  against derived balances.
- No update or delete statement for transfers or ledger entries. Do not add proof
  generation, proof storage, `GET /api/transfers/{id}/proof`, or
  `POST /api/proofs/verify`.
- Integrity check recomputes derived balances and per-currency totals from
  opening balances plus append-only ledger entries. Reconcile per currency and
  return a sorted per-currency totals list. Never add totals across currencies.
  Verify journal rules: each transfer has two entries in one currency, one DEBIT
  destination and one CREDIT source for the same amount; balances never go
  negative. Report problems.
- Validate all inbound DTOs. Use ProblemDetail for errors, with clear status
  codes. No real money, no external calls, no exchange rates. Bind to localhost
  in the default config.
- Tests: unit tests for ledger rules; integration tests with MockMvc for
  currencies, default KES accounts, USD accounts, disabled currency, account
  filtering, same-currency transfer, cross-currency rejection, overdraft,
  destination limit, idempotent replay, conflict, concurrent duplicate retry,
  failure rollback, derived balances, append-only behavior, and per-currency
  integrity.

Frontend work is owned by the Frontend Engineer. Do not edit `frontend/`.
Root build files are owned by the Platform Engineer. If you need a dependency,
note it in `.agent-done`; use only dependencies already declared in the module
poms (`spring-boot-starter-web`, `spring-boot-starter-validation`,
`spring-boot-starter-jdbc`, H2, test starter, and the local modules).

## v0.2.0 notes (append-only)

- App version is exposed in the API via `GET /api/version` and the `X-App-Version` response header.
- Administrators can create local users from the admin UI; backend `POST /api/admin/users` supports this.
- `TransferConcurrencyAndRollbackTest` now cleans shared H2 data after each test to avoid CI contamination.
- Real-time development uses the backend on `http://127.0.0.1:8080` and the Vite dev server for the UI.

## v0.2.1 notes (append-only)

- API routes now use the `/api/v1/...` URL prefix. The temporary `/api/version` endpoint and `X-App-Version` header were removed.
- The admin panel can create users through `POST /api/v1/admin/users`.
- Frontend and acceptance tests use `/api/v1/...`.


## v0.2.2 notes (append-only)

- Correction: the v0.2.0 note about `GET /api/version` and `X-App-Version` is historical. Version is in the URL path as `/api/v1`; no version endpoint or header exists.
