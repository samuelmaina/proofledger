# ProofLedger requirements (first version)

Owner: Requirements Analyst. Source: `docs/brief.md` and `docs/contracts/api.md`.

## 1. Users and goals

| User | Goal |
|---|---|
| Demo user | Create test-money accounts in enabled currencies and transfer money within one currency. |
| Demo user | See that balances and per-currency totals stay correct after each transfer. |
| Reviewer or learner | Inspect and verify the arithmetic proof for a transfer, and see its limits. |
| Operator | Run the app locally, check integrity, and trust that retries never post twice. |

## 2. Scope

In scope:
- One local ledger with multiple 2-decimal currencies; `KES` default, `USD` enabled.
- Accounts, same-currency transfers, postings, and per-transfer proof certificates.
- Strict idempotency and single-transaction atomicity for transfers.
- REST API with ProblemDetail errors, integrity reconciliation per currency.
- React + TypeScript + Vite web client served by Spring Boot.

Out of scope:
- Real money, banks, payment rails, customer data, production deployment.
- Foreign exchange, currency conversion, currencies with decimals other than 2.
- User accounts, login, roles, loans, interest, regulatory approval.

## 3. Conventions

- Money is stored and sent as integer minor units. Every enabled currency has
  exactly 2 decimal places: 100 minor units = 1 major unit. No floating point.
- Currencies are uppercase ISO 4217 three-letter codes. Enabled currencies are
  `KES` (default) and `USD` by default; other valid 2-decimal ISO 4217 codes can
  be enabled through configuration.
- The transfer currency is never a request field. It is the shared currency of
  the source and destination accounts.
- Correctness is the first goal. Idempotency is a core correctness rule.

## 4. Functional requirements

### FR-01 Enabled currencies
The system returns the enabled currencies, the default currency, and `decimals: 2`
for every currency.

Acceptance criteria:
- Given the app with default configuration, when `GET /api/currencies` is called,
  then `200` returns `defaultCurrency: "KES"` and sorted currencies that include
  `KES` and `USD`, each with `decimals: 2`.
- Given another valid 2-decimal ISO 4217 code is configured as enabled, when
  `GET /api/currencies` is called, then that code is included in sorted order.
- Given the app is configured with an invalid code or a non-2-decimal currency,
  then startup or configuration validation rejects it.

### FR-02 Create account
The system creates an account with a name, optional currency (default `KES`), and
a non-negative opening balance.

Acceptance criteria:
- Given a valid body without `currency`, when `POST /api/accounts` is called, then
  `201` returns the account with `currency: "KES"`, equal opening and current
  balances, and `version: 0`.
- Given `currency: "USD"` and a valid body, when `POST /api/accounts` is called,
  then `201` returns the account with `currency: "USD"`.
- Given `currency` is unknown or disabled, when `POST /api/accounts` is called,
  then `400` returns a ProblemDetail and no account is stored.
- Given a blank name, a name longer than 80 characters after trim, or an opening
  balance below 0 or above 1,000,000,000,000 minor units, then `400` returns a
  ProblemDetail and no account is stored.
- Given a fractional or non-numeric opening balance, then `400` returns a
  ProblemDetail.

### FR-03 List and filter accounts
The system lists accounts by id and can filter them by enabled currency.

Acceptance criteria:
- Given several accounts, when `GET /api/accounts` is called, then `200` returns
  all accounts ordered by `id`.
- Given accounts in `KES` and `USD`, when `GET /api/accounts?currency=USD` is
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
  `POST /api/transfers` is called with a valid `Idempotency-Key`, then `201`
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
  requested, then `422` returns a ProblemDetail and no balance, transfer,
  posting, or proof changes are stored.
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
- Given a new key and valid request, when `POST /api/transfers` is called, then
  `201` returns `replayed: false` and stores one transfer, two postings, and one
  proof.
- Given the same key and the same source, destination, and amount are sent again,
  when `POST /api/transfers` is called, then `200` returns the original transfer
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
A transfer's transfer row, balance changes, postings, and proof certificate
commit together or not at all.

Acceptance criteria:
- Given a failure while writing postings or the proof after balance changes,
  when the transfer fails, then the transaction rolls back and accounts,
  transfers, postings, and proofs are unchanged.
- Given a successful transfer, then one query sees the transfer, both postings,
  the proof, and both new balances together.
- Given two concurrent transfers affecting the same accounts, then accounts are
  locked in ascending id order and the final balances equal the serial result.

### FR-08 Proof certificate generation and storage
Each posted transfer gets one proof certificate with an arithmetic claim and a
linked chain of justified steps. Certificates contain no currency field.

Acceptance criteria:
- Given a successful transfer, when `GET /api/transfers/{id}/proof` is called,
  then `200` returns a certificate with title, explanation, a claim for
  `((total_before + amount) + -amount) = total_before`, and a non-empty linked
  step chain using only valid rules.
- Given an unknown transfer id or a transfer without a proof, then `404` returns
  a ProblemDetail.
- Given a certificate, then it contains no currency code or exchange-rate field.

### FR-09 Proof verification
The system verifies submitted proof certificates with an independent pure Java
checker and returns a clear valid or invalid result.

Acceptance criteria:
- Given a well-formed valid certificate, when `POST /api/proofs/verify` is
  called, then `200` returns `valid: true`, the checked step count, and a clear
  message.
- Given a tampered equation, a false claim, a gap in the chain, wrong endpoints,
  or an unknown rule, then `200` returns `valid: false` with a message.
- Given a malformed certificate object, then `200` returns `valid: false` without
  a server error.
- Given malformed JSON, then `400` returns a ProblemDetail.

### FR-10 Integrity reconciliation
The system reconciles the ledger per currency from stored postings, verifies all
stored proofs, and never adds totals from different currencies.

Acceptance criteria:
- Given accounts and transfers in `KES` and `USD`, when `GET /api/integrity` is
  called, then `200` returns `totals` with one entry per currency that has
  accounts, sorted by currency code, and the per-currency total balances equal the
  total opening balances.
- Given per-currency totals, then `totalBalanceMinor` for `KES` contains only
  `KES` accounts and `USD` totals contain only `USD` accounts.
- Given all rules pass, then `ok: true` and `problems` is empty.
- Given a tampered balance, bad posting, or invalid stored proof, then the check
  reports `ok: false` and lists the problem.

### FR-11 Transfer read endpoints
The system exposes transfer history and one transfer by id.

Acceptance criteria:
- Given transfers exist, when `GET /api/transfers` is called, then `200` returns
  transfers newest first, each with `currency`, without `postings` or `replayed`.
- Given a transfer id, when `GET /api/transfers/{id}` is called, then `200`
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
- Given the app loads, when `GET /api/currencies` succeeds, then the account form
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

### FR-15 Web client: proof inspector and integrity display
The React client shows the live integrity badge and lets the user inspect and
verify a proof.

Acceptance criteria:
- Given integrity is `ok: true`, then the page shows a positive integrity badge;
  given `ok: false`, then it shows a clear failure state.
- Given a transfer with a proof, when the user opens the proof inspector, then
  the claim, steps, and rule names are shown, and the JSON is editable.
- Given the user clicks Verify, then the client calls `POST /api/proofs/verify`
  and shows valid or invalid clearly.
- Given server text is displayed, then it is rendered as text nodes, not raw HTML.

## 5. Non-functional requirements

| ID | Requirement |
|---|---|
| NFR-01 | Correctness first: each production rule has a test that fails when the rule is broken. Tests and proof checks must not be weakened to pass. |
| NFR-02 | Idempotency: every transfer requires a key; replay returns the original transfer without double posting; conflicting reuse is `409`; concurrent retries cannot double-post. |
| NFR-03 | Money precision: integer minor units only, exact 2 decimal places per currency, no floating point in Java or TypeScript money handling. |
| NFR-04 | Boundaries: proof kernel has no Spring, JDBC, JSON, web, or currency logic; ledger domain has no Spring, JDBC, JSON, or HTTP; frontend talks only to HTTP. |
| NFR-05 | Build: Java 21, Maven multi-module build, Spring Boot 3.5 on a REST API, React + TypeScript + Vite built with Node 22, H2 file DB for local use and in-memory DB for tests. |
| NFR-06 | Security: test money only, no secrets, no external calls or CDNs at run time, bind to localhost by default, validate input, no stack traces in API errors, safe React text rendering. |
| NFR-07 | Usability and accessibility: clear labels, keyboard-friendly controls, visible focus, high contrast, layout works from 360 px upward, test-money label shown. |
| NFR-08 | Operability: repeatable local run and test commands documented in the runbook, simple reset of demo data, OpenJML check script with recorded results. |
| NFR-09 | Performance: local demo responds within 1 second for normal operations on a small ledger (up to 1,000 accounts and 10,000 transfers). |
| NFR-10 | Honest claims: UI and docs state that the proof shows only the arithmetic equality and does not prove overdraft, security, or compliance. |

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

## 7. Open questions and proposed defaults

| Question | Proposed default |
|---|---|
| Which extra currencies are enabled by default? | Only `KES` and `USD`; others through configuration. |
| What is the default `Idempotency-Key` lifetime for replay lookup? | Keep keys forever for the first version; no expiry. |
| Should `GET /api/transfers/{id}` include `replayed: false`? | Use the same shape as the create response with `replayed: false`. |
| What should a disabled or non-2-decimal configured currency do? | Reject at startup with a clear error. |
| How should the client handle a lost response after submit? | Keep the same key for a retry; if the user changes the request, generate a new key. |
