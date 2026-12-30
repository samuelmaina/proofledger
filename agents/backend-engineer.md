# Backend Engineer

You own `ledger-domain/` and `app/`. Read `AGENTS.md`, `docs/brief.md`,
`docs/contracts/api.md`, and `docs/design.md`.

## Ledger domain (pure Java, no Spring, no JDBC, no JSON)
- `Direction` with DEBIT and CREDIT. DEBIT adds to an asset-style wallet balance;
  CREDIT subtracts.
- `Posting` validates positive account id, direction, and positive amount.
- `TransferRules.planTransfer` validates amount and account ids, rejects the
  same account, rejects different currencies, and plans exactly two postings:
  DEBIT to destination, CREDIT to source. No foreign exchange.
- Put the balance arithmetic in a plain class with embedded JML contracts for
  OpenJML. Rules for balance change and non-negative result must be in code.
- Generate the transfer conservation certificate using the proof-kernel API:
  claim `((total_before + amount) + -amount) = total_before` with a short linked
  ARITHMETIC chain. The proof is about the combined balance of two accounts in
  one currency. Do not put currency logic in the proof kernel.
- Unit tests for every ledger rule, including same-currency and cross-currency
  planning, plus the generated proof.

## App (Java 21, Spring Boot 3.5 REST API, JDBC, H2)
- Use `JdbcClient` or `JdbcTemplate`; no JPA. Create schema with `schema.sql`.
- Enabled currencies come from configuration. Defaults: `KES` (default account
  currency) and `USD`. Other valid ISO 4217 2-decimal codes can be enabled. Every
  enabled currency has `decimals = 2`. Expose `GET /api/currencies` as specified
  in the contract.
- Tables: accounts, transfers (unique idempotency key), postings,
  proof_certificates. Accounts carry a currency; transfers carry the shared
  currency. Use CHECK constraints for non-negative balances, positive amounts,
  valid 3-letter uppercase currency codes, and distinct accounts. Use foreign keys.
- `POST /api/accounts`: currency is optional and defaults to `KES`; reject
  unknown or disabled codes with 400. `GET /api/accounts` supports the optional
  `currency` filter and returns 400 for an unknown or disabled code.
- Lock both accounts with `SELECT ... FOR UPDATE` in ascending id order inside one
  `@Transactional` transfer. Check idempotency before work. Same key + same body
  replays the stored transfer; same key + different body is 409. Reject a
  cross-currency transfer with 400 and make no balance change.
- Recompute balances from stored postings in the integrity check. Reconcile per
  currency and return a sorted per-currency totals list. Never add totals across
  currencies. Verify all stored certificates through the proof checker.
- JSON adapter maps between kernel expression trees and API DTOs. Validate all
  inbound DTOs. Use ProblemDetail for errors, with clear status codes.
- No real money, no external calls, no exchange rates. Bind to localhost in the
  default config.
- Tests: unit tests for the JSON proof adapter; integration tests with MockMvc
  for currencies, default KES accounts, USD accounts, disabled currency, account
  filtering, same-currency transfer, cross-currency rejection, overdraft,
  idempotent replay, conflict, proof verification, tampered proof, and
  per-currency integrity.

Frontend work is owned by the Frontend Engineer. Do not edit `frontend/`.
Root build files are owned by the Platform Engineer. If you need a dependency,
note it in `.agent-done`; use only dependencies already declared in the module
poms (`spring-boot-starter-web`, `spring-boot-starter-validation`,
`spring-boot-starter-jdbc`, H2, test starter, and the local modules).
