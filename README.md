# ProofLedger

### A fintech ledger that proves its own math.

[![Status](https://img.shields.io/badge/status-first%20version%20(local%20demo)-16a34a)](docs/plan.md)

ProofLedger is a small multi-currency fintech ledger. Its first goal is
correctness: safe retries, idempotent transfers, and an append-only ledger. Core
balance rules carry Java Modeling Language (JML) contracts. OpenJML checks those
contracts to prove code correctness. Proofs apply to the code, not to each
transaction.

**Status: first version plus read-only admin panel (local test-money demo).**
Requirements, design, backend, React client, platform build, security review, QA
acceptance tests, and code review are complete in the versioned release branch
`release/v0.1.0`. The read-only admin panel is at `/admin`. Checks run and recorded:

- `mvn -B verify` builds the ledger domain, frontend, and app; all Java tests pass
  (11 domain tests and 29 app tests).
- App tests also pass against local PostgreSQL (`proofledger_test`).
- `npm test` in `frontend/` passes 15 Vitest tests; `npm run build` succeeds.
- `tests/run-acceptance.sh` passes 14 default-config checks (including `/admin`),
  1 extra-currency check, and the invalid-currency startup check.
- `scripts/verify-openjml.sh` with OpenJML 21.0.30 exits 0 on `LedgerLaws`.
- Code review verdicts: APPROVE WITH COMMENTS. See `docs/test-plan.md`,
  `docs/proofs.md`, `docs/reviews/integration-review.md`, and
  `docs/reviews/admin-panel-review.md`.

The admin panel is read-only and uses existing GET endpoints only. It has no login
in this local version; authentication is required before any shared deployment.

## The idea

A transfer adds money to one account and removes the same amount from another
account in the same currency.

```text
total_after = ((total_before + amount) + -amount)
            = (total_before + (amount + -amount))
            = (total_before + 0)
            = total_before
```

Money is stored as whole minor units. Every enabled currency has exactly 2
decimal places, so 1 major unit equals 100 minor units. For example, `2.25` is
stored and computed as `225` minor units. All arithmetic uses exact integers,
never floating point.

The proof checks the code itself. JML contracts state the balance rules, and
OpenJML checks them. There is no proof certificate for each transaction.
Transfers and ledger entries are append-only, balances come from opening
balances plus entries, and the integrity check reconciles each currency.

OpenJML proves only the contracts written in code. Database rules, HTTP input,
concurrency, and idempotency have their own code guards and tests.

## Correctness first

Correctness is the main goal. Every rule has a test. No test or proof check is
weakened to make another pass. Idempotency is a core correctness rule:

- Every transfer requires an `Idempotency-Key`.
- The same key with the same request returns the original transfer and never
  posts twice.
- The same key with a different request is rejected.
- A retry after a timeout or crash cannot double-post. The key check, both
  account locks, new ledger entries, and the transfer row work in one
  transaction.
- Ledger entries are append-only. The code has no update or delete path for
  them. Each account balance is its opening balance plus its ledger entries.

## Planned stack

- **Language:** Java 21
- **Backend:** REST API with Spring Boot 3.5, JDBC, and PostgreSQL (in-memory H2 for tests); append-only ledger
- **Correctness:** JML contracts in ledger code, checked with OpenJML 21.0.30
- **Frontend:** React and TypeScript, built with Vite; Spring Boot serves it
- **Tests:** JUnit 5 and HTTP tests; Vitest and React Testing Library
- **Money:** integer minor units only, exactly 2 decimal places for every
  currency. `KES` is default (shown as `KSh`); `USD` (`$`) is also enabled.
  Other 2-decimal ISO 4217 currencies can be enabled. No floating point.

## Planned rules

- Each account has one currency. Totals in different currencies are never added.
- For each currency, total balances equal total opening balances.
- Transfers happen only between accounts with the same currency. No FX.
- Each transfer has two ledger entries in one currency for the same amount: one
  debit to the destination and one credit to the source. A transfer never makes
  an account balance negative.
- A transfer stores its transfer row and ledger entries together, or not at all.

The API shapes are in [docs/contracts/api.md](docs/contracts/api.md).

## How the team works

The Delivery Lead coordinates roles for requirements, design, proof, backend,
frontend, platform, QA, security, and code review. Each role owns fixed paths in
[agents/](agents/). Work is test-first and reaches `main` after review. Rules are
in [AGENTS.md](AGENTS.md); workflow is in [docs/workflow.md](docs/workflow.md).

## Scope and limits

This is a **test-money demo** for learning and review. It is not ready for real
money. It will not connect to banks or payment rails, do foreign exchange, hold
customer data, or claim regulatory approval. A checked contract shows that the
stated arithmetic holds for all allowed inputs. It does not make the whole
system secure, solvent, or compliant. Full scope: [docs/brief.md](docs/brief.md).

## About

Built by **Samuel Maina**, a software engineer with 4 years of experience.

- GitHub: [@samuelmaina](https://github.com/samuelmaina)
- Repository: [samuelmaina/proofledger](https://github.com/samuelmaina/proofledger)
