# Risk review (first version)

Owner: Security and Compliance Reviewer. This is a review of the first-version
code and design, not legal advice. Real-money or public use needs qualified legal
and security review. No certification is claimed.

Legend for status:
- **Fixed in this version**: rule is enforced in code, constraints, or tests.
- **Accepted for the local demo**: acceptable only for local test-money use.
- **Required before real-money or public deployment**: must be fixed first.

## Money and ledger rules

| ID | Risk | Severity | Status | Mitigation and evidence |
|---|---|---|---|---|
| MON-01 | Client sends a negative, zero, fractional, or too-large amount or opening balance. | High | Fixed in this version | Server DTO validation and service guards reject non-positive/out-of-range values; Jackson float-to-int coercion is disabled; DB CHECK constraints enforce positive amounts and balance bounds; integration tests cover each case. |
| MON-02 | Concurrent transfers overdraw an account or lose an update. | High | Fixed in this version | Transfers run in one transaction, lock both account rows with `SELECT ... FOR UPDATE` in ascending id order, and derive balances from opening balance plus entries; concurrent retry test posts once and integrity check stays ok. |
| MON-03 | Destination balance exceeds the limit. | Medium | Fixed in this version | Service checks destination balance plus amount against `MAX_BALANCE`; DB CHECK constraint; boundary tests. |
| MON-04 | Integer overflow in money math or integrity totals. | Medium | Fixed in this version for per-account math; accepted for local demo for aggregate sums | Per-account values and amounts are bounded to `1_000_000_000_000`; JML contracts state bounds and OpenJML proves `debit`/`credit`/`conservation`. Integrity totals use `long` sums; overflowing would need about 9 million accounts at the cap. Use `BigInteger` before real deployment. |
| MON-05 | Transfer to the same account. | Medium | Fixed in this version | Service and domain rule reject it; DB CHECK `source_account_id <> destination_account_id`; tests. |
| MON-06 | Duplicate retry posts twice. | High | Fixed in this version | `Idempotency-Key` required (1-80 visible ASCII chars); unique key on `transfers`; replayed same request returns the original transfer with `replayed: true` and adds no entries; same key with different body returns 409; concurrent same-key test posts once; a failed write rolls back. |
| MON-07 | Idempotency replay check races on different account pairs. | High | Fixed in this version | Unique key insert is the arbiter; the loser rolls back and re-reads the committed transfer in a fresh read, then replays or returns 409; rollback test covers no partial rows. |
| MON-08 | Ledger rows can be changed or deleted through the app. | High | Fixed in this version in app code; accepted for local demo at the DB permission layer | No update or delete endpoint, repository method, or SQL statement exists for `transfers` or `ledger_entries`; append-only test checks no update/delete paths; integrity recomputes balances and journal rules. The H2 demo user still has full database rights and the file DB can be edited by the local operator. Production needs a restricted database role with only INSERT/SELECT on these tables. |
| MON-09 | Balance cache drifts from entries. | Medium | Fixed in this version | No stored balance column; every balance is derived from opening balance plus entries; integrity recomputes per currency. |
| MON-10 | Wrong or damaged ledger rows (missing entry, wrong direction, negative balance, unbalanced currency totals). | High | Fixed in this version (detection) | `GET /api/v1/integrity` checks journal rules, derived balances and per-currency reconciliation and reports `ok: false` with problems; tests cover a bad transfer row and reconciliation. Detection does not repair rows; the operator must investigate. |
| MON-11 | Idempotency keys never expire, so the table grows without bound. | Low | Accepted for the local demo | Keys are kept forever for the first version; add retention or archival before a public deployment. |

## Multi-currency and precision

| ID | Risk | Severity | Status | Mitigation and evidence |
|---|---|---|---|---|
| CUR-01 | Cross-currency transfer or silent FX. | High | Fixed in this version | Transfer takes no currency; service, domain `TransferRules`, DB constraints and integrity reject different account currencies with 400 and no entries; no exchange-rate code exists; tests cover cross-currency rejection. |
| CUR-02 | Unknown, disabled, or non-2-decimal currency accepted. | Medium | Fixed in this version | `CurrencyCatalog` validates enabled and default codes against an ISO 4217 2-decimal allow-list; invalid configuration fails startup; API rejects unknown/disabled codes with 400; tests cover EUR disabled, JPY/KWD/ZZZ rejected. |
| CUR-03 | Totals from different currencies are added or compared. | High | Fixed in this version | Totals are computed and returned per currency, sorted by code; UI and tests show separate currency rows; integrity checks each currency on its own. |
| CUR-04 | More than 2 decimals accepted or rounded silently. | Medium | Fixed in this version | API uses integer minor units only and disables float coercion; frontend parser rejects 3-decimal, signed, non-numeric, empty, and over-limit input instead of rounding; tests cover these cases. |
| CUR-05 | A valid 2-decimal ISO 4217 code is missing from the allow-list and cannot be enabled. | Low | Accepted for the local demo | The list covers active 2-decimal ISO codes; adding a new ISO code needs a code change. Documented in `.agent-done` of the Backend Engineer. |
| CUR-06 | Others display currency incorrectly. | Low | Fixed in this version | `KES` shows `KSh`, `USD` shows `$`, other enabled codes show their ISO code, always with 2 decimals; tests cover formatting. |

## Input, rendering, and client

| ID | Risk | Severity | Status | Mitigation and evidence |
|---|---|---|---|---|
| WEB-01 | SQL injection through request fields. | High | Fixed in this version | All SQL uses parameterized `JdbcClient` queries; no string concatenation of user input. |
| WEB-02 | Stored or reflected XSS in the React UI. | High | Fixed in this version | Server text is rendered as React text nodes; no `dangerouslySetInnerHTML` or raw HTML insertion; tests and code review confirm. |
| WEB-03 | Client trusts its own amount or currency choice. | Medium | Fixed in this version | Server re-validates currency, same-currency accounts, amount bounds, limits, and balances; the client destination filter is only a usability aid. |
| WEB-04 | Error responses leak stack traces, SQL, or secrets. | Medium | Fixed in this version | `ProblemDetail` errors use clear status codes and messages; unexpected errors return generic "unexpected failure"; no stack traces or SQL details are returned. |
| WEB-05 | Malformed JSON or missing headers produce 500. | Low | Fixed in this version | `ApiExceptionHandler` maps malformed bodies, missing `Idempotency-Key`, wrong types, and unsupported methods to 400/405/415. |
| WEB-06 | Unsafe build output: source maps, secrets, or CDN assets. | Medium | Fixed in this version | Vite production build has no source maps by default; `frontend/dist`, `node_modules`, `.tools`, `data`, and agent files are ignored by Git; no CDN or external calls in the client; app binds to `127.0.0.1`. |
| WEB-07 | Browser wants a proof certificate endpoint that does not exist. | Low | Fixed in this version | No proof table, proof certificate, or proof endpoint exists; UI explains append-only verification and calls no proof API. |

## Access, transport, and operations

| ID | Risk | Severity | Status | Mitigation and evidence |
|---|---|---|---|---|
| OPS-01 | Local bearer-token authentication and role checks are implemented, but demo credentials and the JWT secret are defaults and there is no CSRF, rate limiting, or actor audit. | High for any shared host | Partially fixed in this version; production hardening still required | `users` and `auth_sessions` (hashed `jti`) tables; Spring Security BCrypt passwords; standard HS256 JWT (Nimbus JOSE+JWT) with 8-hour expiry and logout revocation; bearer auth on every `/api` route except login; ADMIN role checks on `/api/v1/admin/**`; security headers. Bootstrap accounts and JWT secret come from env/config but default values are public. Production still needs TLS, CSRF protection, rate limits, request size limits, account lockout, and actor audit. |
| OPS-02 | No transport security (plain HTTP). | High for public use | Accepted for the local demo; required before public deployment | Local-only demo. Production needs HTTPS and secure headers. |
| OPS-03 | No rate limits or request size limits; a local client could flood the API. | Medium | Accepted for the local demo; required before public deployment | Tomcat/Spring defaults apply; production needs rate limiting, quotas, and request size limits. |
| OPS-04 | No backups, restore procedure, or restricted database permissions. | High for real data | Accepted for the local demo; required before real-money deployment | Local H2 file under `data/`, reset by deleting files. Production needs a managed database, restricted roles (INSERT/SELECT on ledger tables), backups, and restore tests. |
| OPS-05 | Demo credentials and the JWT signing secret are default values in configuration. | Medium for shared hosts | Accepted for the local demo; required before shared use | Defaults are `proofledger-admin`, `proofledger-demo`, and a 32-byte local JWT secret. They must be replaced through `PROOFLEDGER_ADMIN_PASSWORD`, `PROOFLEDGER_DEMO_PASSWORD`, and `PROOFLEDGER_JWT_SECRET`. No other secrets are stored; CI has no secrets. |
| OPS-06 | Unsafe CI or build supply chain. | Medium | Fixed in this version for pinning; accepted for local demo for dependency review | `npm ci` uses the committed lockfile; GitHub Actions use major-version refs; no secrets. Production should pin actions by SHA and run dependency and container scanning. |
| OPS-07 | Database tampering by a local operator goes unnoticed until integrity check. | Medium | Accepted for the local demo | Integrity check reports problems after the fact; production needs append-only storage or WORM audit, restricted roles, and monitoring. |
| OPS-08 | The read-only admin panel at `/admin` now requires an ADMIN JWT, but its data is still exposed to any valid admin and it has no additional audit. | Medium for shared hosts | Partially fixed in this version | `/admin` is gated client-side and `/api/v1/admin/users` requires ADMIN. Ledger and user data remain read-only. Production still needs TLS, rate limits, audit logging, and protection of all admin routes. |

## Claim accuracy

| ID | Risk | Severity | Status | Mitigation and evidence |
|---|---|---|---|---|
| CLM-01 | Docs or UI imply OpenJML proves the whole system, each transaction, or compliance. | High (trust) | Fixed in this version | README, proofs, design, UI claim text, and handoffs state that OpenJML proves only the contracts on `LedgerLaws` over integer minor units; SQL, HTTP, concurrency, idempotency, currency configuration, and the UI are covered by code guards, constraints, and tests. |
| CLM-02 | Per-transfer proof certificates are promised. | Medium | Fixed in this version | No certificate, proof table, or proof endpoint exists; verification is explained as append-only entries plus per-currency integrity. |
| CLM-03 | Docs imply real-money safety or regulatory approval. | High (trust) | Fixed in this version | Brief, README, and UI say test money only; no certifications or legal compliance are claimed. |

## Open items before any real-money or public use

1. Keep the new JWT and role checks. Add HTTPS, CSRF protection, rate limits, request size limits, account lockout, and audit logging before any shared or public use.
2. Use a production database with a restricted role that has only INSERT and SELECT on `transfers` and `ledger_entries`, plus backups and restore drills.
3. Replace `long` integrity totals with exact `BigInteger` sums and add idempotency-key retention.
4. Pin CI actions by commit SHA and add dependency/vulnerability scanning.
5. Obtain qualified security, legal, and compliance review for the target jurisdiction.
