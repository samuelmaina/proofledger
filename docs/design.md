# ProofLedger design (first version)

Owner: Solution Architect. Sources: `docs/brief.md`, `docs/requirements.md`,
`docs/contracts/api/v1.md`.

## 1. Context and constraints

ProofLedger is a local test-money ledger. It must keep the core balance rules
correct, make transfer retries safe with idempotency, and verify transactions
from an append-only ledger. Proofs are for code correctness only: JML contracts
on core balance arithmetic are checked with OpenJML. There is no per-transfer
proof certificate, proof table, or proof endpoint.

Constraints:
- Java 21, Maven multi-module build, Spring Boot 3.5 REST API, JDBC, and H2.
- React + TypeScript + Vite client, built to `frontend/dist` and served by Spring
  Boot as static files. The browser uses only HTTP.
- Money is integer minor units. Every enabled currency has exactly 2 decimal
  places: `2.25` major units is `225` minor units. No floating point.
- `KES` is the default currency; `USD` is also enabled by default. Other valid
  2-decimal ISO 4217 codes can be enabled through configuration. No FX.

## 2. Modules and dependency direction

```text
app (Java 21, Spring Boot REST, JDBC, H2)
  -> ledger-domain (pure Java ledger rules, append-only entry rules, LedgerLaws)
frontend (React + TypeScript + Vite; HTTP API only)
```

Allowed imports:
- `ledger-domain`: Java standard library and `LedgerLaws`. No Spring, JDBC, JSON,
  HTTP, or web imports. Pure value objects, rules, and unit tests.
- `LedgerLaws`: only Java standard library (and JML comments). No framework or
  currency logic; it works on minor-unit `long` values.
- `app`: Spring Boot, JDBC, H2, DTOs, controllers, service, repository, schema,
  and a static resource copy of `frontend/dist`. It calls `ledger-domain` with
  plain Java calls. No SQL or JSON leaks into `ledger-domain`.
- `frontend`: React, TypeScript, Vite, and a typed HTTP client. No database
  access, no proof endpoint calls, no CDN.

Ownership boundary: Proof Engineer owns `LedgerLaws.java` and `docs/proofs.md`.
Backend Engineer owns the rest of `ledger-domain/` and `app/`. Platform Engineer
owns root build files, scripts, and CI. Frontend Engineer owns `frontend/`.

## 3. Currency design

- The currency catalogue is configuration: code, `decimals = 2`, and whether it is
  enabled. Defaults are `KES` (default) and `USD`. Configuration validation rejects
  invalid ISO 4217 3-letter codes or currencies with decimals other than 2.
- Accounts store one currency code. Transfers do not take a currency field; their
  currency is the shared currency of source and destination. Cross-currency
  transfers are rejected with `400` and add no entries. No exchange rate exists.
- Totals are computed and returned separately for each currency. They are never
  summed or compared across currencies.
- `LedgerLaws` has no currency concept. Its arithmetic is over minor-unit integers
  because every enabled currency has the same 2-decimal scale.

## 4. Data model and SQL constraints

Money columns are `BIGINT` minor units. Limit `MAX_BALANCE = 1_000_000_000_000`
and `MAX_AMOUNT = 1_000_000_000_000`; these bounds keep all intermediate sums
inside `long` without overflow.

### accounts
| Column | Type | Rules |
|---|---|---|
| `id` | identity primary key | positive |
| `name` | varchar(80) | trimmed length 1..80 |
| `currency` | char(3) | uppercase 3-letter code; enabled at app level |
| `opening_balance_minor` | bigint | check `>= 0 and <= 1_000_000_000_000` |
| `created_at` | timestamp with time zone | not null |
| `version` | bigint | starts at 0; returned in API |

There is no stored current balance column. Balance is derived, so it cannot drift
from the ledger entries.

### transfers (append-only)
| Column | Type | Rules |
|---|---|---|
| `id` | identity primary key | positive |
| `idempotency_key` | varchar(80) | not null, unique |
| `source_account_id` | bigint | foreign key accounts(id), not null |
| `destination_account_id` | bigint | foreign key accounts(id), not null |
| `currency` | char(3) | not null |
| `amount_minor` | bigint | check `> 0 and <= 1_000_000_000_000` |
| `created_at` | timestamp with time zone | not null |

Check `source_account_id <> destination_account_id`.

### ledger_entries (append-only)
| Column | Type | Rules |
|---|---|---|
| `id` | identity primary key | positive; append order |
| `transfer_id` | bigint | foreign key transfers(id), not null |
| `account_id` | bigint | foreign key accounts(id), not null |
| `direction` | varchar(6) | check in (`DEBIT`, `CREDIT`) |
| `amount_minor` | bigint | check `> 0 and <= 1_000_000_000_000` |
| `currency` | char(3) | not null |
| `created_at` | timestamp with time zone | not null |

Check unique `(transfer_id, direction)` so one transfer has at most one DEBIT and
one CREDIT. Check currency matches the transfer and source/destination accounts at
the app layer; integrity verifies it again. The app has no `UPDATE` or `DELETE`
statement for `transfers` or `ledger_entries`, and no repository method for them.
The API exposes no update or delete paths. A production database should also grant
only `INSERT` and `SELECT` on these tables; for this local demo the code and tests
enforce the rule.

No `proof_certificates` table exists.

### Derived balance and totals
For account `a`:
```text
balance(a) = opening_balance_minor(a)
           + sum(amount_minor for DEBIT entries on a)
           - sum(amount_minor for CREDIT entries on a)
```
For currency `c`:
```text
total_balance(c) = sum(balance(a) for cur(a) = c)
total_opening(c) = sum(opening_balance_minor(a) for cur(a) = c)
```
Journal entries move value inside one currency, so for every currency
`total_balance(c) = total_opening(c)`. Use `BigInteger` or checked `long` sums in
the integrity service; per-account values are bounded, total sums over many rows
must not wrap silently.

## 5. Idempotent transfer transaction

Request body fields used for matching: `sourceAccountId`, `destinationAccountId`,
`amountMinor`. The currency is implied by the two accounts. The header
`Idempotency-Key` is required and must be 1 to 80 visible characters.

Algorithm inside one `@Transactional` service method:
1. Validate request shape, positive amount within bounds, distinct accounts, and
   header. Resolve both accounts or return `404`.
2. Check source and destination share an enabled currency; else `400`.
3. Lock both account rows with `SELECT ... FOR UPDATE` in ascending `id` order.
   This prevents deadlocks and serializes operations on the same account pair.
4. Look up the transfer by `idempotency_key`.
   - Found and request fields match: load its two entries and return `200` with
     the original transfer and `replayed: true`. Add no rows.
   - Found and request fields differ: return `409`.
5. Derive source and destination balances from opening balances plus existing
   ledger entries. Reject source balance below amount (`422`) or destination
   balance plus amount above `MAX_BALANCE` (`422`).
6. Plan the two entries with `TransferRules`: DEBIT to destination, CREDIT to
   source, same amount and currency. Use `LedgerLaws` for balance arithmetic.
7. `INSERT` the transfer row with its unique idempotency key, then `INSERT` the two
   ledger entries. Never update or delete existing rows.
8. Commit. Return `201` with `replayed: false`.

Concurrent retry with the same key and same accounts: the second request waits on
the account locks, then step 4 sees the committed transfer and replays it. If two
requests with the same key use different account pairs, both can pass step 4 and
race at the unique key insert. The loser gets a unique constraint violation,
rolls back fully, then reads the committed transfer in a fresh read: matching
request returns the original with `replayed: true`; different request returns
`409`. No partial entries commit and no transfer posts twice.

Retry after a client timeout: the same key finds the committed transfer and
replays it. If the first request rolled back, the retry posts once. A crash rolls
back the transaction, so transfer and entries are all or nothing. Idempotency keys
do not expire in the first version.

## 6. Code-correctness proofs (OpenJML)

`LedgerLaws` is a pure Java class with JML contracts, for example:
- `debit(balance, amount)` requires `balance` in `0..MAX_BALANCE` and `amount` in
  `1..MAX_AMOUNT`, requires `balance + amount <= MAX_BALANCE`; ensures result equals
  `\old(balance) + amount`.
- `credit(balance, amount)` requires `balance >= amount` and `amount > 0`; ensures
  result equals `\old(balance) - amount` and result is at least zero.
- A conservation helper shows that equal debit and credit changes leave the sum of
  two balances unchanged.

The Platform Engineer script `scripts/verify-openjml.sh` runs OpenJML 21.0.30 on
`LedgerLaws.java` and records the result. OpenJML proves only these contracts and
assumptions. It does not prove SQL constraints, transactions, row locking,
idempotency, HTTP validation, currency configuration, or the React client; those
are covered by guards and tests. The proof is about the code, not each transfer.

## 7. Transaction verification and integrity

`GET /api/v1/v1/integrity` recomputes from stored rows and returns `ok`, `totals`,
`accountsChecked`, `transfersChecked`, and `problems` (no certificate count).
Checks, per currency where relevant:
- Each account balance derived from opening plus entries is at least 0 and at most
  `MAX_BALANCE`; stored opening balance is valid.
- For each currency, total derived balance equals total opening balance.
- Each transfer has exactly two entries in the transfer currency: one DEBIT to
  destination and one CREDIT to source with the same amount. Both accounts share
  the transfer currency and differ.
- No transfer is missing entries or has extra entries; no entry has an unknown
  account or transfer.
- Totals are grouped by currency and sorted by code; different currencies are
  never added.

The integrity check is how a transaction is verified from the append-only ledger.
There is no per-transfer proof endpoint.

## 8. API and error mapping

Endpoints: `POST /api/v1/v1/auth/login`, `GET /api/v1/v1/auth/me`, `POST /api/v1/v1/auth/logout`,
`GET/POST /api/v1/v1/admin/users`, `GET /api/v1/v1/currencies`, `POST/GET /api/v1/v1/accounts`,
`POST/GET /api/v1/v1/transfers`, `GET /api/v1/v1/transfers/{id}`, `GET /api/v1/v1/integrity`.
No proof endpoints exist. All `/api/v1` endpoints except login require a bearer
token; `/api/v1/v1/admin/**` also requires the `ADMIN` role.

Status mapping: `400` invalid input, bad `Idempotency-Key`, unknown/disabled
currency, or cross-currency transfer; `404` missing account or transfer; `409`
idempotency conflict; `422` insufficient funds or balance limit; `500` unexpected
failure. Errors use `ProblemDetail` with `status`, `title`, and `detail` and no
stack traces or secrets. DTO validation happens in `app`; domain rules in
`ledger-domain`; JSON shapes follow `docs/contracts/api/v1.md`.

## 9. Frontend design

- React + TypeScript + Vite with Tailwind CSS v4 utilities and a small CSS
theme layer for light/dark and accent tokens.
- One typed API client module; components never call `fetch` directly. It adds
the bearer token from browser storage and reports `401`/`403` errors.
- Account and transfer forms parse major-unit text exactly to minor-unit integers:
  accept at most 2 decimals, reject extra decimals instead of rounding. For
  example `2.25` sends `225`, and `25.5` sends `2550`. No floating point.
- Summary and account lists show one total per currency; never combine currencies.
  `KES` shows as `KSh`, `USD` as `$`, others by code, always 2 decimals.
- Transfer form filters destinations to accounts in the same currency as the
  selected source. It generates an `Idempotency-Key` per request, reuses it for a
  retry after a network error, and uses a new key when source, destination, or
  amount changes.
- Transfer activity shows two entries and marks replayed responses.
- The verification view explains append-only verification and shows the live
  integrity badge. There is no proof inspector and no proof API call.
- React renders server text as text nodes; no raw HTML insertion. Accessible labels,
  visible focus, high contrast, and layout from 360 px upward.

## 10. Admin panel

The web client serves a read-only operator view at `/admin`. It uses the existing
read endpoints only: `GET /api/v1/v1/currencies`, `GET /api/v1/v1/accounts`,
`GET /api/v1/v1/transfers`, `GET /api/v1/v1/transfers/{id}`, and `GET /api/v1/v1/integrity`. No API
contract change is needed.

- Spring Boot forwards `GET /admin` and `GET /admin/` to `/index.html` so a
  direct link works in the packaged jar. The React entry point selects the admin
  view for that path and the ledger view for `/`.
- The admin view shows integrity status and problems, per-currency totals (never
  combined), the default and enabled currencies with `decimals: 2`, full account
  records, and full transfer entries (DEBIT and CREDIT postings).
- It shows the "Test money only" label and a local notice. Ledger data stays
  read-only; ADMIN users can create users through `POST /api/v1/admin/users`.
- It requires a signed-in `ADMIN` user. A `USER` gets a forbidden view and no
  admin link. The panel stays read-only for ledger data and adds only a read-only
  user list from `GET /api/v1/v1/admin/users`.
- It shows the "Test money only" label and a local read-only notice.

## 11. Failure modes and limits

| Failure | Mitigation |
|---|---|
| Duplicate submit or retry after timeout | Unique idempotency key, lock order, replay check, conflict 409; integration and concurrency tests. |
| Two same-key requests race on different account pairs | Unique key insert; loser rolls back, then replays or returns 409. |
| Partial transfer write or crash | Single transaction; transfer and both entries commit or roll back together. |
| Concurrent transfers on the same accounts | `SELECT ... FOR UPDATE` in ascending account id order; final balances match serial result. |
| Balance cache drift | No stored balance; all balances derived from opening balance plus entries. |
| Accidental ledger mutation | No update/delete code path or endpoint; append-only tests and integrity checks. |
| Cross-currency or disabled currency | Domain and app validation; no FX; rejected with 400 and no entries. |
| Money rounding or floating error | Integer minor units everywhere; frontend rejects more than 2 decimals. |
| JML contract missed or wrong | JUnit tests on same laws; OpenJML script fails on failed obligation; docs state limits. |
| Large sums overflow | Account and amount bounds keep values small; totals use safe/BigInteger sums; tests cover boundaries. |
| Tampered database rows | Integrity recomputes balances/totals and checks journal rules, reporting problems. |
| OpenJML or H2 mismatch with production DB | Local demo only; production DB permissions, backups, and more tests are out of scope. |
| Admin direct link fails in packaged app | Explicit `/admin` forward to `/index.html`; backend test and black-box acceptance check. |
| Admin panel exposes ledger data to an unauthorized user | Bearer authentication on every `/api/v1` route except login; `ADMIN` role check on `/api/v1/v1/admin/**`; client hides `/admin` from `USER`; backend, acceptance, and client tests. |
| Stolen or leaked browser token | HS256 JWT signed with a configured 32+ byte secret, hashed `jti` session row, 8-hour expiry, logout revokes, server-side auth filter, security headers; localStorage risk accepted for local demo. |
| Password database leak | Spring Security BCrypt hashes (strength 10, fresh salt); generic login error; no hash in any response. |
| Login brute force | Accepted for local demo on localhost; rate limiting and lockout are required before shared or public use. |

Not proved by OpenJML: SQL schema and constraints, transaction isolation, lock
behavior, idempotency under concurrency, HTTP and JSON validation, currency
configuration, frontend parsing/rendering, security, and compliance. Those rely on
code guards, tests, and the limits listed in `README.md` and `docs/brief.md`.

## 12. Authentication, authorization, and themed UI (v0.2.0)

Two new tables support auth: `users` (unique username, BCrypt password hash from
Spring Security's `BCryptPasswordEncoder`, role `ADMIN` or `USER`, enabled flag,
created time) and `auth_sessions` (unique SHA-256 hash of the JWT `jti`, user
id, created time, expiry time). No ledger table changes. Tokens are standard
HS256 JWTs signed with Nimbus JOSE+JWT and a configured secret. A servlet filter
verifies the JWT signature and claims, loads the user by the hashed `jti`
session row, checks `ADMIN` for `/api/v1/v1/admin/**`, writes ProblemDetail
`401`/`403` errors, and adds basic security headers. Bootstrap users come from configuration and environment
variables. The React client stores the token, shows a login screen when needed,
hides `/admin` from `USER`, and uses Tailwind CSS v4 with light/dark and accent
tokens, motion, and responsive layouts. See ADR 0003 and the accepted proposal
`docs/proposals/api/v1-auth.md`.
