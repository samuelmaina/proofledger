# ProofLedger

### A test-money fintech ledger that proves its own math, built with agentic software engineering.

[![Status](https://img.shields.io/badge/status-v0.2.0%20local%20demo-16a34a)](docs/plan.md)

ProofLedger is a small multi-currency ledger for test money. It is also a working
example of agentic software engineering: a human owner set the goal, and a set of
specialist agents delivered requirements, design, proof, backend, frontend,
platform, QA, security, and code review work.

The app keeps core balance rules in plain Java with JML contracts. OpenJML checks
those contracts. Each transaction is verified from an append-only ledger and
per-currency reconciliation. There is no per-transaction proof certificate.

## Screenshots

User dashboard:

![ProofLedger user dashboard](docs/images/proofledger-ledger.png)

Admin dashboard:

![ProofLedger admin dashboard](docs/images/proofledger-admin.png)

## What it does

- Creates accounts in enabled 2-decimal currencies. `KES` is the default and
  `USD` is also enabled. Other valid ISO 4217 2-decimal codes can be enabled.
- Transfers money between two accounts in the same currency.
- Rejects cross-currency transfers, overdrafts, and balance-limit breaches.
- Requires an `Idempotency-Key` on each transfer. Replay returns the original
  transfer. Conflicting reuse returns `409`.
- Derives every balance from opening balance plus append-only ledger entries.
- Reconciles each currency on every read.
- Provides a React web client with login, themes, and a read-only admin panel.
- Lets an `ADMIN` create local users from the admin panel.

## Agentic software engineering showcase

This repository shows a small software team working through roles:

| Role | Owns | Description |
|---|---|---|
| Delivery Lead | Plan, integration, merge decisions | Coordinates the team, plans work, and merges approved changes. |
| Requirements Analyst | `docs/requirements.md` | Turns the product brief into clear requirements and acceptance criteria. |
| Solution Architect | `docs/design.md`, `docs/adr/` | Designs modules, data model, and architecture decisions. |
| Proof Engineer | `LedgerLaws.java`, `docs/proofs.md` | Writes and checks JML contracts for core balance math. |
| Backend Engineer | `ledger-domain/`, `app/` | Builds ledger rules, REST API, database, and transactions. |
| Frontend Engineer | `frontend/` | Builds the React client and user interface. |
| QA Engineer | `tests/`, `docs/test-plan.md` | Writes and runs acceptance and traceability tests. |
| Security and Compliance Reviewer | `docs/risk-review.md`, `SECURITY.md` | Reviews risks, security gaps, and claim accuracy. |
| Platform Engineer | Build files, scripts, CI, runbook | Maintains build, CI, scripts, and runbook. |
| Code Reviewer | `docs/reviews/` | Reviews code independently and records findings. |

Each role works in its own Git worktree and branch. One writer owns each path.
Work reaches `main` only after QA and Code Reviewer approval. Every handoff
names the first failing check and the passing check.

Key practices shown:

- Test-first work for code and non-code tasks.
- Role boundaries and written proposals for shared changes.
- JML contracts and OpenJML code-correctness checks.
- Append-only ledger rules in code, SQL constraints, and tests.
- Integration review, security review, and QA traceability.
- CI build, frontend build, acceptance tests, and proof checks.

## Software engineering principles

- Money is an integer number of minor units. No floating point is used for
  money. Proof: `ledger-domain/.../LedgerLaws.java` uses `long` minor units and
  `frontend/src/money.test.ts` checks 2-decimal formatting.
- Each account has one currency. Transfers are allowed only between accounts
  with the same currency. Proof: `LedgerService` rejects different currencies
  and `ProofLedgerIntegrationTest` covers cross-currency rejection.
- For each currency, total balances equal total opening balances. Proof:
  `LedgerService` reconciliation and `IntegrityResponse` per currency.
- Transfers and ledger entries are append-only. There are no update or delete
  paths. Proof: `app/src/main/resources/schema.sql` constraints and repository
  code with insert-only methods.
- Each account balance is derived from its opening balance plus postings. Proof:
  `LedgerService` derives balances from `account` and `ledger_entry`.
- A credit never makes its account balance negative. Proof: `LedgerLaws.credit`
  and `InsufficientFundsException` path.
- Every posted transfer has debit total equal to credit total. Proof:
  `LedgerService` posts one debit and one credit for each transfer.
- Totals in different currencies are never added or compared. Proof: per-currency
  totals in `IntegrityResponse` and `App.tsx` rendering.
- Core balance arithmetic lives in `LedgerLaws` with no framework or currency
  logic. OpenJML checks its JML contracts. Proof: `scripts/verify-openjml.sh`.

### Mathematical proof for JML and OpenJML

Let `b` be a balance and `a` be an amount, both in minor units.

- Debit: `debit(b, a) = b + a`
  - requires: `0 <= b <= MAX_BALANCE`, `0 < a <= MAX_AMOUNT`, `b + a <= MAX_BALANCE`
  - ensures: result equals `b + a` and stays within `[0, MAX_BALANCE]`
- Credit: `credit(b, a) = b - a`
  - requires: `0 <= b <= MAX_BALANCE`, `0 < a <= MAX_AMOUNT`, `b >= a`
  - ensures: result equals `b - a` and stays `>= 0`
- Conservation: `credit(s, a) + debit(t, a) = s + t`
  - requires: balances and limits as above, and `s >= a`, `t + a <= MAX_BALANCE`
  - ensures: the combined total before and after the transfer is equal

OpenJML checks these exact preconditions and postconditions against the Java
implementation in `LedgerLaws.java`.
- Production rules live in code, not only in documents. Each rule has tests.
  Proof: `app/src/test`, `frontend/src/*.test.tsx`, and `tests/acceptance.py`.

### SOLID and TDD evidence

- Single responsibility: `LedgerLaws` only does balance arithmetic;
  `LedgerService` only orchestrates transfers; repositories only run SQL.
- Open/closed: enabled currencies come from `application.properties`
  (`proofledger.enabled-currencies`) without code changes.
- Dependency inversion: Spring injects services and controllers; the React API
  client centralizes HTTP calls in `frontend/src/api.ts`.
- Test-driven development: tests exist beside the code they check, including
  `LedgerLaws` OpenJML checks, `CurrencyCatalogTest`, `ProofLedgerIntegrationTest`,
  `AuthIntegrationTest`, `TransferConcurrencyAndRollbackTest`, `money.test.ts`,
  `App.test.tsx`, `Theme.test.tsx`, and `tests/acceptance.py`.

## Technology

- Java 21
- Spring Boot 3.5.16 REST API
- JDBC with PostgreSQL for local runs and H2 for tests
- Maven multi-module build
- React 18, TypeScript, Vite, Tailwind CSS v4
- JUnit 5, Vitest, React Testing Library
- JML and OpenJML 21.0.30
- GitHub Actions CI

## Run locally

Prerequisites: JDK 21, Maven 3.9+, Node 22, npm, PostgreSQL 14+.

Create the local database once:

```bash
psql -d postgres -tAc "select 1 from pg_roles where rolname='proofledger'" | grep -q 1 \
  || psql -d postgres -c "create role proofledger login"
psql -d postgres -tAc "select 1 from pg_database where datname='proofledger'" | grep -q 1 \
  || createdb -O proofledger proofledger
psql -d proofledger -c "alter schema public owner to proofledger"
```

Build and start:

```bash
mvn -B verify
java -jar app/target/app-0.2.0-SNAPSHOT.jar
```

Open `http://127.0.0.1:8080/` for the ledger client. Open
`http://127.0.0.1:8080/admin` for the admin panel.

Bootstrap accounts:

- `admin` / `proofledger-admin` (ADMIN)
- `demo` / `proofledger-demo` (USER)

Replace these and set `PROOFLEDGER_JWT_SECRET` to at least 32 bytes before any
shared use.

For frontend development:

```bash
cd frontend
npm ci
npm run dev
```

The Vite dev server on port 5173 proxies `/api` to Spring Boot on port 8080.

## Checks

```bash
mvn -B verify
cd frontend && npm test
tests/run-acceptance.sh
OPENJML_HOME=.tools/openjml scripts/verify-openjml.sh
```

Recorded results: 11 domain tests, 43 app tests, 25 frontend tests, 14 + 1
acceptance checks, and OpenJML exit 0.

## Scope and limits

This is a test-money demo. It is not ready for real money. It does not connect
to banks or payment rails, do foreign exchange, hold customer data, or claim
regulatory approval. OpenJML proves only the contracts written on `LedgerLaws`
over integer minor units. It does not prove SQL, HTTP, concurrency,
idempotency, security, or the React client.

## About

Built by **Samuel Maina**, a software engineer with 4 years of experience.

- GitHub: [@samuelmaina](https://github.com/samuelmaina)
- Repository: [samuelmaina/proofledger](https://github.com/samuelmaina/proofledger)
