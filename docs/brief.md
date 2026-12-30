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
- Generate one proof certificate for each posted transfer.
- Verify a submitted proof certificate and return a clear valid or invalid result.
- Reconcile the ledger from stored postings, currency by currency, and verify all
  stored proofs.
- Show accounts, transfers, per-currency totals, balances, integrity status, and a
  proof inspector in one responsive React web client.

## Out of scope for the first version

Real money, bank connections, foreign exchange, currency conversion, currency
decimal places other than 2, loans, interest, user accounts, roles, production
deployment, and regulatory certification. The security review must list these
gaps before any real-money use.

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
7. **Proof rule:** a proof certificate is valid only when every step follows by
   the stated rule and the steps link the first expression to the claim.
8. **Atomicity rule:** a transfer's balance changes, postings, transfer row, and
   proof row commit together or not at all.

## Architecture direction

Use a modular monolith with dependencies pointing inward:

```text
app (Spring Boot, JDBC, REST, proof JSON adapter)
  -> ledger-domain (pure Java ledger rules and proof generation)
       -> proof-kernel (pure Java expressions, linear normalization, proof checker)
frontend (React + TypeScript, built with Vite; talks only to HTTP API)
```

The proof kernel must not know about accounts, currencies, or transfers. The
ledger domain must not know about HTTP, JSON, SQL, or Spring. The app is the only
module that knows Spring and the database. The frontend has no direct database
access.

## Technology choices for the first version

- Java 21 language level, Maven multi-module build, Spring Boot 3.5.16 REST backend.
- H2 file database for local use, in-memory H2 for tests.
- JUnit 5 for tests.
- OpenJML 21.0.30 for static checks of embedded contracts where the tool can
  prove them. The proof kernel is the general proof checker; OpenJML adds a second,
  independent check on the core balance arithmetic.
- React with TypeScript for the web client, built with Vite. Node 22 and npm are
  needed only to build the client; Spring Boot serves the files in
  `frontend/dist` as static content. Maven copies that build output into the app's
  static resources. No CDN and no direct database access from the browser.

## Proof boundary

The proof kernel proves linear equalities over integers for all inputs. It does
not prove inequalities. The non-overdraft rule is a guarded rule in code and is
checked by tests; it becomes a proved obligation only where the embedded contract
and OpenJML can establish it. Do not describe an equality proof as proof of the
overdraft rule.

A transfer proof is stated in the minor units of one currency. Because the source
and destination must share a currency and no conversion happens, the proof needs
no exchange rate and no currency variable. There is no proof of cross-currency
arithmetic in the first version.
