# ProofLedger requirements (first version)

Owner: Requirements Analyst. Source: `docs/brief.md` and `docs/contracts/api.md`.

## 1. Users and goals

| User | Goal |
|---|---|
| Demo user | Sign in to create test-money accounts in enabled currencies and transfer money within one currency. |
| Demo user | See that balances and per-currency totals stay correct after each transfer. |
| Admin user | Sign in, inspect the read-only admin panel, and list or create local users. |
| Reviewer or learner | Inspect transfer verification from the append-only ledger, the OpenJML code-correctness proof, and their limits. |
| Operator | Run the app locally, check integrity, inspect ledger records in a read-only admin panel, and trust that retries never post twice. |

## 2. Scope

In scope:
- One local ledger with multiple 2-decimal currencies; `KES` default, `USD` enabled.
- Accounts, same-currency transfers, append-only ledger entries, and derived
  balances. Transactions are verified from the append-only ledger.
- Code-correctness proofs: JML contracts in plain Java checked with OpenJML.
  Proofs apply to the code, not to each transaction; no proof certificate.
- Strict idempotency and single-transaction atomicity for transfers.
- REST API with ProblemDetail errors, integrity reconciliation per currency.
- React + TypeScript + Vite web client with Tailwind CSS, served by Spring Boot.
- Read-only admin panel at `/admin` for operator inspection, gated to the `ADMIN` role.
- Local test-user accounts, password login, bearer session tokens, and `ADMIN`/`USER` roles.
- Light and dark themes, accent themes, motion, and a responsive layout.
- Versioned release `v0.2.0`.

Out of scope:
- Real money, banks, payment rails, customer data, production deployment.
- Foreign exchange, currency conversion, currencies with decimals other than 2.
- External identity providers, OAuth, multi-factor login, password reset by email,
  self-service sign-up, per-user data ownership, loans, interest, regulatory approval.

## 3. Conventions

- Money is stored and sent as integer minor units. Every enabled currency has
  exactly 2 decimal places: 100 minor units = 1 major unit. No floating point.
- Currencies are uppercase ISO 4217 three-letter codes. Enabled currencies are
  `KES` (default) and `USD` by default; other valid 2-decimal ISO 4217 codes can
  be enabled through configuration.
- The transfer currency is never a request field. It is the shared currency of
  the source and destination accounts.
- `2.25` major units equals `225` minor units. All money arithmetic and JML
  contracts use integer minor units.
- Correctness is the first goal. Idempotency is a core correctness rule.
  Transfers and ledger entries are append-only, with no update or delete paths.
- Proofs apply to code correctness only. There is no per-transfer proof
  certificate, proof table, or proof endpoint.

## 4. Functional requirements

### FR-01 Enabled currencies
The system returns the enabled currencies, the default currency, and `decimals: 2`
for every currency.

Acceptance criteria:
- Given the app with default configuration, when `GET /api/v1/currencies` is called,
  then `200` returns `defaultCurrency: "KES"` and sorted currencies that include
  `KES` and `USD`, each with `decimals: 2`.
- Given another valid 2-decimal ISO 4217 code is configured as enabled, when
  `GET /api/v1/currencies` is called, then that code is included in sorted order.
- Given the app is configured with an invalid code or a non-2-decimal currency,
  then startup or configuration validation rejects it.

### FR-02 Create account
The system creates an account with a name, optional currency (default `KES`), and
a non-negative opening balance.

Acceptance criteria:
- Given a valid body without `currency`, when `POST /api/v1/accounts` is called, then
  `201` returns the account with `currency: "KES"`, equal opening and current
  balances, and `version: 0`.
- Given `currency: "USD"` and a valid body, when `POST /api/v1/accounts` is called,
  then `201` returns the account with `currency: "USD"`.
- Given `currency` is unknown or disabled, when `POST /api/v1/accounts` is called,
  then `400` returns a ProblemDetail and no account is stored.
- Given a blank name, a name longer than 80 characters after trim, or an opening
  balance below 0 or above 1,000,000,000,000 minor units, then `400` returns a
  ProblemDetail and no account is stored.
- Given a fractional or non-numeric opening balance, then `400` returns a
  ProblemDetail.

### FR-03 List and filter accounts
The system lists accounts by id and can filter them by enabled currency.

Acceptance criteria:
- Given several accounts, when `GET /api/v1/accounts` is called, then `200` returns
  all accounts ordered by `id`.
- Given accounts in `KES` and `USD`, when `GET /api/v1/accounts?currency=USD` is
  called, then `200` returns only `USD` accounts.
- Given an unknown or disabled currency filter, then `400` returns a
  ProblemDetail.
- Given no accounts match a valid filter, then `200` returns an empty array.

### FR-04 Transfer validation and same-currency planning
The system accepts a transfer only between two different existing accounts in the
same enabled currency and plans one DEBIT to the destination and one CREDIT to
the source for the same positive amount.

Acceptance criteria:
- Given two accounts in the same currency and a valid positive amount, when
  `POST /api/v1/transfers` is called with a valid `Idempotency-Key`, then `201`
  returns the transfer with its shared currency, amount, and two postings:
  `DEBIT` destination and `CREDIT` source, both for the full amount.
- Given source and destination are the same account, then `400` returns a
  ProblemDetail and no balance changes.
- Given source and destination have different currencies, then `400` returns a
  ProblemDetail, no balance changes, no transfer row, and no postings are stored.
- Given either account is missing, then `404` returns a ProblemDetail.
- Given the amount is 0, negative, non-integer, or above 1,000,000,000,000 minor
  units, then `400` returns a ProblemDetail.
- Given the `Idempotency-Key` header is missing, empty, or not 1 to 80 visible
  characters, then `400` returns a ProblemDetail.

### FR-05 Overdraft and balance limits
The system rejects a transfer that would overdraw the source or push the
destination above the balance limit.

Acceptance criteria:
- Given the source balance is less than the amount, when a new transfer is
  requested, then `422` returns a ProblemDetail and no transfer or ledger entry
  is stored.
- Given the destination balance plus the amount is above 1,000,000,000,000 minor
  units, then `422` returns a ProblemDetail and nothing is stored.
- Given the source balance exactly equals the amount, then the transfer succeeds
  and the source balance becomes 0.
- Given the destination balance plus the amount exactly equals 1,000,000,000,000
  minor units, then the transfer succeeds.

### FR-06 Idempotent transfer creation
Every transfer requires an `Idempotency-Key`. A replay with the same key and the
same request returns the original transfer and never posts twice. Reuse with a
different request is rejected.

Acceptance criteria:
- Given a new key and valid request, when `POST /api/v1/transfers` is called, then
  `201` returns `replayed: false` and stores one transfer and two ledger entries,
  with no proof certificate.
- Given the same key and the same source, destination, and amount are sent again,
  when `POST /api/v1/transfers` is called, then `200` returns the original transfer
  id and data with `replayed: true`, and account balances, posting count, and
  transfer count do not change.
- Given the same key is reused with a different source account, destination
  account, or amount, then `409` returns a ProblemDetail and nothing changes.
- Given the same request body is sent with a new key, then it is treated as a new
  transfer with a new transfer id.
- Given a concurrent retry with the same key arrives while the first request is in
  progress, then exactly one transfer is posted and the other request replays it
  or fails without a second posting.

### FR-07 Atomic transfer commit
A transfer's transfer row and ledger entries commit together or not at all.

Acceptance criteria:
- Given a failure while writing the transfer row or ledger entries, when the
  transfer fails, then the transaction rolls back and no transfer or ledger
  entry is added.
- Given a successful transfer, then one query sees the transfer and both ledger
  entries together, and derived balances include both entries.
- Given two concurrent transfers affecting the same accounts, then accounts are
  locked in ascending id order and the final derived balances equal the serial
  result.

### FR-08 Append-only ledger entries and derived balances
Each posted transfer appends one DEBIT entry to the destination and one CREDIT
entry to the source for the shared currency and amount. Transfers and ledger
entries are insert-only. Account balances are derived from opening balances plus
ledger entries. No per-transfer proof certificate is stored.

Acceptance criteria:
- Given a successful transfer, then exactly one transfer row and two ledger
  entries are appended, in the shared currency and amount: DEBIT to destination
  and CREDIT to source.
- Given the API, then no endpoint can update or delete a transfer or ledger
  entry, and the code has no update or delete statement for them.
- Given an account, then its balance equals its opening balance plus DEBIT
  entries minus CREDIT entries, with no stored balance cache to drift.
- Given a transfer response or integrity response, then no proof certificate,
  proof field, or `certificatesChecked` count exists.

### FR-09 Code-correctness proofs with JML and OpenJML
The system checks core balance arithmetic in `LedgerLaws` with JML contracts and
OpenJML. Proofs apply to code correctness, not to each transaction.

Acceptance criteria:
- Given `LedgerLaws`, then it has JML contracts for debit, credit, non-negative
  balance, and equal debit/credit conservation over integer minor units (for
  example `2.25` major units is `225` minor units).
- Given the OpenJML check script, then it checks `LedgerLaws` and records the
  command and result; any failed proof obligation makes the script fail.
- Given an invalid credit where amount exceeds balance, or a value outside the
  allowed bounds, then the contract precondition or code guard rejects it and a
  JUnit test proves the rejection.
- Given a valid transfer, then no per-transfer proof certificate is generated,
  stored, or returned, and no proof endpoint exists.
- Given an OpenJML result or proof note, then it does not claim to prove SQL,
  HTTP, concurrency, idempotency, or the React client.

### FR-10 Integrity reconciliation
The system reconciles the ledger per currency from append-only ledger entries,
checks derived balances and journal rules, and never adds totals from different
currencies.

Acceptance criteria:
- Given accounts and transfers in `KES` and `USD`, when `GET /api/v1/integrity` is
  called, then `200` returns `totals` with one entry per currency that has
  accounts, sorted by currency code, and each total balance equals the total
  opening balances for that currency.
- Given per-currency totals, then `totalBalanceMinor` for `KES` contains only
  `KES` accounts and `USD` totals contain only `USD` accounts.
- Given all rules pass, then `ok: true`, `problems` is empty, and the response
  has no `certificatesChecked` field.
- Given a bad ledger entry, missing entry, wrong-currency entry, or negative
  derived balance, then the check reports `ok: false` and lists the problem.

### FR-11 Transfer read endpoints
The system exposes transfer history and one transfer by id.

Acceptance criteria:
- Given transfers exist, when `GET /api/v1/transfers` is called, then `200` returns
  transfers newest first, each with `currency`, without `postings` or `replayed`.
- Given a transfer id, when `GET /api/v1/transfers/{id}` is called, then `200`
  returns the transfer with its postings, matching the create response shape.
- Given an unknown id, then `404` returns a ProblemDetail.

### FR-12 Error responses
All API errors use Spring ProblemDetail JSON with at least `status`, `title`, and
`detail`.

Acceptance criteria:
- Given invalid input, unknown or disabled currency, or cross-currency transfer,
  then the response is `400` ProblemDetail.
- Given a missing account, then the response is `404` ProblemDetail.
- Given an idempotency conflict, then the response is `409` ProblemDetail.
- Given insufficient funds or a balance limit breach, then the response is `422`
  ProblemDetail.
- Given an unexpected failure, then the response is `500` ProblemDetail without
  leaking stack traces or secrets.

### FR-13 Web client: accounts and currencies
The React client loads enabled currencies, creates accounts, lists accounts, and
shows money with exactly 2 decimal places.

Acceptance criteria:
- Given the app loads, when `GET /api/v1/currencies` succeeds, then the account form
  defaults to `KES` and offers `USD` and other enabled currencies.
- Given account rows, `KES` amounts show as `KSh`, `USD` amounts show as `$`, and
  other currencies show their ISO code, always with 2 decimals.
- Given user input `25.5`, then the client sends `2550` minor units; `25` sends
  `2500`; `25.50` sends `2550`; `25.505`, empty, signed, or non-numeric input is
  rejected and not sent, with no silent rounding.
- Given totals in the summary, then each currency has its own total and different
  currencies are never added into one number.

### FR-14 Web client: transfer and idempotency behavior
The React client creates same-currency transfers and keeps retry idempotency
correct.

Acceptance criteria:
- Given a selected source account, then the destination list offers only other
  accounts in the same currency; a cross-currency transfer cannot be submitted.
- Given the user submits a transfer, then the client sends a generated
  `Idempotency-Key` header; on a network retry of the same request it reuses that
  key; after the user changes source, destination, or amount it uses a new key.
- Given a successful transfer, then the client refreshes accounts, transfers,
  and integrity data.
- Given the server returns an error, then the client shows a clear error message.

### FR-15 Web client: transaction verification and integrity display
The React client shows the live integrity badge and shows how each transaction
is verified from the append-only ledger. It has no proof inspector or proof
certificate view.

Acceptance criteria:
- Given integrity is `ok: true`, then the page shows a positive integrity badge;
  given `ok: false`, then it shows a clear failure state.
- Given a transfer, then the activity list shows its two ledger entries (DEBIT
  destination, CREDIT source), and marks a replayed response clearly.
- Given the verification view, then it explains that transactions are verified
  from append-only entries and per-currency integrity, and it never calls a
  proof endpoint.
- Given server text is displayed, then it is rendered as text nodes, not raw HTML.

### FR-16 Web client: read-only admin panel
The React client serves a read-only admin panel at `/admin` for local operator
inspection. It uses only existing read endpoints plus the admin-only user list.
It has no update, delete, or proof controls. Only a signed-in `ADMIN` user can
open it; a `USER` sees a clear forbidden message.

Acceptance criteria:
- Given the built app is running, when `GET /admin` is called, then `200` returns
  the built client HTML shell, and the admin panel renders.
- Given accounts, transfers, and enabled currencies exist, when the admin panel
  loads, then it shows the integrity status and problems, totals per currency
  (never combined), the default currency and enabled currencies with
  `decimals: 2`, full account records (id, name, currency, opening balance,
  balance, version, creation time), and full transfer entries (DEBIT and CREDIT
  postings).
- Given integrity is `ok: false`, then the admin panel shows a clear failure
  state and renders each problem as text.
- Given the admin panel is open, then every API request is a read-only `GET` to
  the existing API; it has no form and no button that changes data, creates
  accounts or transfers, updates or deletes ledger rows, or calls a proof
  endpoint.
- Given the main ledger page for an `ADMIN` user, then it has a link to
  `/admin`; given a `USER`, then it does not show the admin link. Given the admin
  panel, then it has a link back to `/`, the signed-in user, a logout control,
  the "Test money only" label, and a local read-only notice.
- Given the admin panel, then tables have captions and headers, controls are
  keyboard usable, and the layout works from 360 px upward.
- Given the `ADMIN` user, then the panel lists local users without password data.

### FR-17 Local authentication
The system checks a username and password for a local test user and starts a
short-lived bearer JWT session token.

Acceptance criteria:
- Given a valid bootstrap `ADMIN` username and password, when
  `POST /api/v1/auth/login` is called, then `200` returns a bearer `token`, `tokenType`,
  `expiresAt`, and the user (`id`, `username`, `role`, `enabled`, `createdAt`) with
  no password or hash field.
- Given a wrong password or unknown username, then `401` returns a generic
  ProblemDetail "invalid username or password" and no token; the response does not
  reveal which field failed.
- Given a missing or invalid username or password field, then `400` returns a
  ProblemDetail.
- Given a valid token, when `GET /api/v1/auth/me` is called with
  `Authorization: Bearer <token>`, then `200` returns the user.
- Given a valid token, when `POST /api/v1/auth/logout` is called, then `204` is
  returned and the token cannot be used again (`401` on later calls).
- Given an expired, unknown, or malformed token, then `401` returns a ProblemDetail
  and `WWW-Authenticate: Bearer`.
- Passwords are stored only as salted BCrypt hashes using Spring Security's
  password hasher and verifier. Tokens are standard HS256 JWTs signed with a
  server secret (Nimbus JOSE+JWT), with `sub`, `uid`, `role`, `jti`, `iss`, `iat`,
  and `exp` claims. The `jti` is stored only as a SHA-256 hash so logout can
  revoke it. Bootstrap users and the JWT secret come from configuration and
  environment variables, never hard-coded production secrets.

### FR-18 Authorization by role
All ledger API endpoints require authentication. The `ADMIN` role has extra user
management access. A signed-in `USER` cannot call admin endpoints.

Acceptance criteria:
- Given no `Authorization` header, when any `/api` endpoint other than
  `POST /api/v1/auth/login` is called, then `401` returns a ProblemDetail and no
  ledger data.
- Given a valid `USER` token, then currencies, accounts, transfers, and integrity
  endpoints return their normal responses.
- Given a valid `USER` token, when `GET /api/v1/admin/users` or
  `POST /api/v1/admin/users` is called, then `403` returns a ProblemDetail.
- Given a valid `ADMIN` token, then `GET /api/v1/admin/users` returns users ordered by
  id without password hashes, and `POST /api/v1/admin/users` creates a user with a
  valid username, a password of 12 to 128 characters, and role `ADMIN` or `USER`.
- Given a duplicate username, then `409` returns a ProblemDetail. Given an invalid
  username, password, or role, then `400` returns a ProblemDetail.
- Client-side, `/admin` is shown only to an `ADMIN`; a `USER` gets a forbidden
  view and no admin link. The server still enforces every API rule.

### FR-19 Modern, themed, responsive UI
The web client uses Tailwind CSS and provides a modern look with themes,
controlled animations, and a responsive layout.

Acceptance criteria:
- The header, login screen, ledger, and admin panel share one visual system built
  with Tailwind CSS utility classes and theme tokens.
- The user can switch between light and dark themes and between at least three
  accent themes. The choice is saved in the browser.
- Cards and controls have subtle motion (entry, hover, press, status changes).
  Motion is reduced or removed when the user prefers reduced motion.
- Layout works from 360 px upward with no horizontal page overflow; tables scroll
  inside their card. Controls keep visible focus and accessible labels.
- The signed-in username, role, logout action, theme controls, and app version
  `v0.2.0` are visible where useful, and the "Test money only" label is always
  shown.

## 5. Non-functional requirements

| ID | Requirement |
|---|---|
| NFR-01 | Correctness first: each production rule has a test that fails when the rule is broken. Core balance arithmetic has JML contracts checked with OpenJML. Tests and proof checks must not be weakened to pass. |
| NFR-02 | Idempotency: every transfer requires a key; replay returns the original transfer without double posting; conflicting reuse is `409`; concurrent retries cannot double-post. |
| NFR-03 | Money precision: integer minor units only, exact 2 decimal places per currency, no floating point in Java or TypeScript money handling. |
| NFR-04 | Boundaries: LedgerLaws is plain Java with JML and has no Spring, JDBC, JSON, web, or currency logic; ledger domain has no Spring, JDBC, JSON, or HTTP; frontend talks only to HTTP. |
| NFR-05 | Build: Java 21, Maven multi-module build, Spring Boot 3.5 on a REST API, React + TypeScript + Vite + Tailwind CSS built with Node 22, H2 for tests and PostgreSQL for local run. App version `0.2.0`. |
| NFR-06 | Security: test money only, no external calls or CDNs at run time, bind to localhost by default, validate input, no stack traces in API errors, safe React text rendering, BCrypt password hashes, standard HS256 JWT bearer tokens with hashed `jti` revocation rows, bearer auth on all `/api` routes except login, role checks for admin routes, security response headers. Bootstrap credentials and JWT secret must be changed or supplied by environment before shared use. |
| NFR-07 | Usability and accessibility: clear labels, keyboard-friendly controls, visible focus, high contrast in light and dark themes, layout works from 360 px upward, test-money label shown, reduced-motion support. |
| NFR-08 | Operability: repeatable local run and test commands documented in the runbook, simple reset of demo data, OpenJML check script for LedgerLaws with recorded results. |
| NFR-09 | Performance: local demo responds within 1 second for normal operations on a small ledger (up to 1,000 accounts and 10,000 transfers). |
| NFR-10 | Honest claims: UI and docs state that OpenJML checks only the stated code contracts and does not prove SQL, HTTP, concurrency, idempotency, security, or compliance. Transactions are verified from the append-only ledger. |

## 6. Requirement-to-test trace table

QA fills the test IDs and results later.

| Requirement | Test ID(s) | Result |
|---|---|---|
| FR-01 | TBD | TBD |
| FR-02 | TBD | TBD |
| FR-03 | TBD | TBD |
| FR-04 | TBD | TBD |
| FR-05 | TBD | TBD |
| FR-06 | TBD | TBD |
| FR-07 | TBD | TBD |
| FR-08 | TBD | TBD |
| FR-09 | TBD | TBD |
| FR-10 | TBD | TBD |
| FR-11 | TBD | TBD |
| FR-12 | TBD | TBD |
| FR-13 | TBD | TBD |
| FR-14 | TBD | TBD |
| FR-15 | TBD | TBD |
| FR-16 | TBD | TBD |
| FR-17 | TBD | TBD |
| FR-18 | TBD | TBD |
| FR-19 | TBD | TBD |

## 7. Open questions and proposed defaults

| Question | Proposed default |
|---|---|
| Which extra currencies are enabled by default? | Only `KES` and `USD`; others through configuration. |
| What is the default `Idempotency-Key` lifetime for replay lookup? | Keep keys forever for the first version; no expiry. |
| Should `GET /api/v1/transfers/{id}` include `replayed: false`? | Use the same shape as the create response with `replayed: false`. |
| What should a disabled or non-2-decimal configured currency do? | Reject at startup with a clear error. |
| How should the client handle a lost response after submit? | Keep the same key for a retry; if the user changes the request, generate a new key. |
