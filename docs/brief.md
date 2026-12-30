# ProofLedger product brief

Status: fixed scope from the product owner for the first version.

## Problem

Small ledger demos show balances, but they do not show why the balances can be
trusted. ProofLedger records test-money transfers and gives every transfer a
machine-checkable arithmetic proof that the combined balance of its two accounts
does not change. The code also checks the wider ledger rules on every read.

## First version scope

- One ledger with one currency, stored as integer minor units. The web screen
  labels it as test USD and sends cents to the API.
- Create accounts with a name and a non-negative opening balance.
- Transfer a positive amount between two different accounts.
- Reject a transfer that would overdraw the source account or exceed the amount
  limit.
- Require an `Idempotency-Key` on each transfer. A retry with the same key and
  same body returns the original transfer. The same key with a different body is
  a conflict.
- Generate one proof certificate for each posted transfer.
- Verify a submitted proof certificate and return a clear valid or invalid result.
- Reconcile the ledger from stored postings and verify all stored proofs.
- Show accounts, transfers, balances, integrity status, and a proof inspector in
  one responsive web page.

## Out of scope for the first version

Real money, bank connections, multi-currency, loans, interest, user accounts,
roles, production deployment, and regulatory certification. The security review
must list these gaps before any real-money use.

## Required properties

Let `opening(a)` be account `a`'s opening balance in minor units, `delta(p)` be
`+amount` for a DEBIT posting and `-amount` for a CREDIT posting.

1. **Value rule:** for every account `a`, `balance(a) = opening(a) + sum(delta(p)
   for postings p on a)`. Stored balances are a cache of this value.
2. **Non-negative rule:** every account balance is at least zero.
3. **Journal rule:** each transfer has exactly two postings with a positive
   amount: one DEBIT and one CREDIT for the same amount.
4. **Conservation rule:** `sum(balance(a)) = sum(opening(a))` for all accounts.
5. **Overdraft rule:** a CREDIT posting is accepted only when the account balance
   before it is at least the amount.
6. **Proof rule:** a proof certificate is valid only when every step follows by
   the stated rule and the steps link the first expression to the claim.
7. **Atomicity rule:** a transfer's balance changes, postings, transfer row, and
   proof row commit together or not at all.

## Architecture direction

Use a modular monolith with dependencies pointing inward:

```text
app (Spring Boot, JDBC, REST, proof JSON adapter)
  -> ledger-domain (pure Java ledger rules and proof generation)
       -> proof-kernel (pure Java expressions, linear normalization, proof checker)
frontend (static HTML, CSS, JavaScript; talks only to HTTP API)
```

The proof kernel must not know about accounts or transfers. The ledger domain
must not know about HTTP, JSON, SQL, or Spring. The app is the only module that
knows Spring and the database. The frontend has no direct database access.

## Technology choices for the first version

- Java 17 language level, Maven multi-module build, Spring Boot 3.5.16.
- H2 file database for local use, in-memory H2 for tests.
- JUnit 5 for tests.
- OpenJML 21.0.30 for static checks of embedded contracts where the tool can
  prove them. The proof kernel is the general proof checker; OpenJML adds a second,
  independent check on the core balance arithmetic.
- No frontend framework or build step. Maven copies `frontend/` into the app's
  static resources.

## Proof boundary

The proof kernel proves linear equalities over integers for all inputs. It does
not prove inequalities. The non-overdraft rule is a guarded rule in code and is
checked by tests; it becomes a proved obligation only where the embedded contract
and OpenJML can establish it. Do not describe an equality proof as proof of the
overdraft rule.
