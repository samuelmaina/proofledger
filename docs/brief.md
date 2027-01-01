# ProofLedger product brief

Status: fixed scope from the product owner for the first version.

## Problem

Small ledger demos show balances, but they do not show why the balances can be
trusted. ProofLedger records test-money transfers and gives every transfer a
machine-checkable arithmetic proof that the combined balance of its two accounts
does not change. The code also checks the wider ledger rules on every read.

## First version scope

- One ledger with many currencies. Each account has one currency, stored as an
  uppercase ISO 4217 three-letter code.
- Every enabled currency uses exactly 2 decimal places. One major unit is 100
  minor units, so `2500` minor units means `25.00` in any enabled currency.
- `KES` (Kenyan shilling, shown as `KSh`) is the default currency. `USD` (US
  dollar) is also enabled by default. Other valid ISO 4217 currencies with 2
  decimal places can be enabled through configuration. Currencies are data, not
  hard-coded branches in the business rules.
- Create accounts with a name, an enabled currency (default `KES`), and a
  non-negative opening balance.
- Transfer a positive amount between two different accounts that use the same
  currency. Reject a cross-currency transfer. There is no foreign exchange or
  conversion in the first version.
- Reject a transfer that would overdraw the source account or exceed the amount
  limit.
- Require an `Idempotency-Key` on each transfer. A retry with the same key and
  same body returns the original transfer. The same key with a different body is
  a conflict.
- Record each transfer with append-only ledger entries: one DEBIT to the
  destination and one CREDIT to the source for the same amount in the shared
  currency. The code has no update or delete path for transfers or entries.
- Derive each account balance from its opening balance plus its ledger entries.
- Check the code itself: write core balance arithmetic in plain Java with JML
  contracts and check the contracts with OpenJML. Proofs apply to code
  correctness, not to each transaction. No per-transfer proof certificate.
- Reconcile the ledger from append-only entries, currency by currency, and
  verify journal rules, balances, and idempotency records.
- Show accounts, transfers, per-currency totals, balances, integrity status, and
  transfer verification in one responsive React web client.

## Out of scope for the first version

Real money, bank connections, foreign exchange, currency conversion, currency
decimal places other than 2, per-transaction proof certificates, loans,
interest, production-grade user management, production deployment, and regulatory
certification. The security review must list these gaps before any real-money
use.

## Required properties

Let `cur(a)` be account `a`'s currency, `opening(a)` its opening balance in minor
units of that currency, and `delta(p)` be `+amount` for a DEBIT posting and
`-amount` for a CREDIT posting.

1. **Value rule:** for every account `a`, `balance(a) = opening(a) + sum(delta(p)
   for postings p on a)`. Stored balances are a cache of this value.
2. **Non-negative rule:** every account balance is at least zero.
3. **Journal rule:** each transfer has exactly two postings with a positive
   amount in one currency: one DEBIT and one CREDIT for the same amount.
4. **Same-currency rule:** both accounts of a transfer have the same enabled
   currency. Reject a cross-currency transfer. An unknown or disabled currency is
   rejected when an account is created.
5. **Currency conservation rule:** for every enabled currency `c`,
   `sum(balance(a) for cur(a) = c) = sum(opening(a) for cur(a) = c)`. Totals in
   different currencies are never added or compared.
6. **Overdraft rule:** a CREDIT posting is accepted only when the account balance
   before it is at least the amount.
7. **Code-correctness rule:** core balance arithmetic is written in plain Java
   with JML contracts and checked with OpenJML. OpenJML proves the stated
   contracts over integer minor units. Proofs are for code correctness, not for
   each transaction.
8. **Atomicity rule:** a transfer's transfer row and ledger entries commit
   together or not at all. A failed transfer adds no entries and changes no
   balance.
9. **Append-only rule:** transfers and ledger entries are insert-only. The code
   has no update or delete path for them. Balances and per-currency totals are
   derived from opening balances plus ledger entries.
10. **Idempotency rule:** an `Idempotency-Key` is unique. The same key and same
    request return the original transfer and never add entries twice. The same
    key with a different request is rejected.

## Architecture direction

Use a modular monolith with dependencies pointing inward:

```text
app (Java 21, Spring Boot REST API, JDBC, H2)
  -> ledger-domain (pure Java ledger rules, append-only entry rules, JML contracts)
frontend (React + TypeScript, built with Vite; talks only to HTTP API)
```

The ledger domain must not know about HTTP, JSON, SQL, or Spring. Core balance
arithmetic lives in a plain Java class with JML contracts and has no framework
or currency logic. OpenJML checks those contracts. The app is the only module
that knows Spring and the database. The frontend has no direct database access.

## Technology choices for the first version

- Java 21 language level, Maven multi-module build, Spring Boot 3.5.16 REST backend.
- H2 file database for local use, in-memory H2 for tests.
- JUnit 5 for tests.
- OpenJML 21.0.30 to check JML contracts on the core balance arithmetic in
  ledger code. These proofs cover code correctness only, not each transaction.
- React with TypeScript for the web client, built with Vite. Node 22 and npm are
  needed only to build the client; Spring Boot serves the files in
  `frontend/dist` as static content. Maven copies that build output into the app's
  static resources. No CDN and no direct database access from the browser.

## Code-correctness boundary

Proofs apply to the code, not to individual transactions. Each transfer is
verified from the append-only ledger: the integrity check recomputes balances and
per-currency totals from opening balances plus ledger entries, checks the journal
rules, and checks for negative balances.

JML contracts and OpenJML check only the arithmetic statements written on the
core ledger code, over integer minor units. They do not prove SQL constraints,
transactions, concurrency, idempotency, HTTP handling, or the React client. Those
rules are enforced by code guards and tests. Do not describe an OpenJML result as
proof of the whole system.

All enabled currencies use exactly 2 decimal places, so amounts are whole minor
units: `2.25` major units equals `225` minor units. Core arithmetic and its
contracts use these integers. Because source and destination must share one
currency and no conversion happens, no exchange-rate arithmetic is needed or
proved. Cross-currency transfers are rejected by code and tests.
