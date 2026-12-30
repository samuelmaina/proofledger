# ADR 0001: Modular monolith with REST app, React client, and append-only ledger

Status: accepted. Date: 2026-12-30.

## Context

ProofLedger is a small test-money ledger for public learning and review. It needs:
- clear separation between pure ledger rules and framework/database code;
- code-correctness proofs on core balance arithmetic with JML and OpenJML;
- safe idempotent transfers and append-only ledger entries;
- a typed React client with no direct database access;
- a simple, repeatable local build on Java 21 and Node 22.

Earlier drafts proposed a separate proof-kernel module that generated a proof
certificate for every transfer. The product owner changed the direction: proofs
must check code correctness only, and each transaction must be verified from an
append-only ledger instead of a per-transfer certificate.

## Decision

Use a Maven multi-module modular monolith with these parts:

1. `ledger-domain`: pure Java value objects and rules for accounts, transfers,
   directions, entries, and balance derivation. No Spring, JDBC, JSON, or HTTP.
   It calls `LedgerLaws`, which holds JML contracts checked by OpenJML. No
   proof-kernel module and no per-transfer proof certificates.
2. `app`: Java 21 Spring Boot 3.5 REST API with JDBC and H2. It owns controllers,
   validation, `ProblemDetail` errors, repositories, schema, the transactional
   transfer service, integrity reconciliation, and the static copy of the React
   build. It is the only module that knows Spring and SQL.
3. `frontend`: React + TypeScript built with Vite. It uses one typed HTTP client
   and talks only to `/api`. Vite writes `frontend/dist`. Maven copies only
   `frontend/dist` into the app's static resources, and Spring Boot serves those
   files. The browser never touches the database. No server-side rendering and no
   CDN.
4. Database tables `transfers` and `ledger_entries` are append-only: only INSERT
   and SELECT paths exist. Account balances and per-currency totals are derived
   from opening balances plus entries. A unique idempotency key on transfers prevents
   double posting.
5. JML contracts live on `LedgerLaws`; `scripts/verify-openjml.sh` runs OpenJML
   21.0.30 on that file. The OpenJML result is a code-correctness check, not a
   runtime certificate.

Dependencies point one way: `app -> ledger-domain`; `frontend` depends only on the
HTTP contract. `LedgerLaws` depends only on the Java standard library.

## Alternatives

- **Microservices** for ledger, proof, and API: rejected for the first version.
  More moving parts, network failure modes, and deployment work for a local demo.
- **Separate proof-kernel with per-transfer certificates**: rejected by the
  product owner. Proofs are simpler and more useful as OpenJML checks on the
  core code; transactions are verified from append-only entries.
- **Stored mutable balance column**: rejected. A cache can drift. Deriving
  balances from opening balances plus append-only entries keeps one source of
  truth; small-demo performance is acceptable.
- **JPA**: rejected. Spring JDBC with explicit SQL keeps locking, append-only
  inserts, and constraints visible and easy to test.
- **Server-side templates or static HTML**: rejected. The product owner chose
  React + TypeScript + Vite with a REST API; the client must not have database
  access.
- **External database**: rejected for the first version. H2 file storage and
  in-memory test storage keep the demo local and repeatable.

## Consequences

Positive:
- One local build (`mvn -B verify` plus frontend build) and one runnable app.
- Pure ledger rules are easy to test; `LedgerLaws` can be checked by OpenJML
  without Spring or SQL.
- Append-only entries plus derived balances remove cache drift and give a clear
  transaction verification story.
- Idempotency and locking are explicit in one service, making concurrency tests
  practical.
- Browser bundle is separate from Java code and is served statically.

Negative and risks:
- Balances are computed by aggregating entries; slower for very large ledgers,
  acceptable within the stated small-demo limits.
- Append-only is enforced by code paths, tests, and integrity checks; the local
  H2 demo does not add separate database permissions. Production use needs
  database-level guards.
- Two build toolchains: JDK 21 and Node 22 are needed to package the app.
- OpenJML proves only the contracts on `LedgerLaws`; SQL, HTTP, concurrency,
  idempotency, currency config, and the UI still need tests and review.
- A single deployable app still needs clear package boundaries inside `app` to
  avoid framework code leaking into domain rules.
