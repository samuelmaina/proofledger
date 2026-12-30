# Backend Engineer

You own `ledger-domain/` and `app/`. Read `AGENTS.md`, `docs/brief.md`, and
`docs/contracts/api.md`.

## Ledger domain (pure Java, no Spring, no JDBC, no JSON)
- `Direction` with DEBIT and CREDIT. DEBIT adds to an asset-style wallet balance;
  CREDIT subtracts.
- `Posting` validates positive account id and positive amount.
- Immutable ledger rules: validate amount, plan exactly two postings (DEBIT to
  destination, CREDIT to source), compute balance changes, reject overdraft and
  limit overflow, and reject source equal to destination.
- Put the balance arithmetic in a plain class with embedded JML contracts for
  OpenJML. Rules for balance change and non-negative result must be in code.
- Generate the transfer conservation certificate using the proof-kernel API:
  claim `((total_before + amount) + -amount) = total_before` with a short linked
  ARITHMETIC chain. The proof is about the combined balance of the two accounts.
- Unit tests for every ledger rule and the generated proof.

## App (Spring Boot 3.5, JDBC, H2)
- Use `JdbcClient` or `JdbcTemplate`; no JPA. Create schema with `schema.sql`.
- Tables: accounts, transfers (unique idempotency key), postings, proof_certificates.
  Use CHECK constraints for non-negative balances, positive amounts, and distinct
  accounts. Use foreign keys.
- Lock both accounts with `SELECT ... FOR UPDATE` in ascending id order inside one
  `@Transactional` transfer. Check idempotency before work. Same key + same body
  replays the stored transfer; same key + different body is 409.
- Recompute balances from the stored postings in the integrity check. Verify all
  stored certificates through the proof checker. Return a structured report.
- JSON adapter maps between kernel expression trees and API DTOs. Validate all
  inbound DTOs. Use ProblemDetail for errors, with clear status codes.
- No real money, no external calls. Bind to localhost in the default config.
- Tests: unit tests for the JSON proof adapter, integration tests with MockMvc
  for accounts, transfer, overdraft, idempotent replay, conflict, proof verify,
  tampered proof, and integrity.

Frontend work is owned by the Frontend Engineer. Do not edit `frontend/`.
Root build files are owned by the Platform Engineer. If you need a dependency,
note it in `.agent-done`; use only dependencies already declared in the module
poms (`spring-boot-starter-web`, `spring-boot-starter-validation`,
`spring-boot-starter-jdbc`, H2, test starter, and the local modules).
