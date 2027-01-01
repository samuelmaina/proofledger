# Code review: integrated first version

Reviewer: Code Reviewer (independent of the authors). Scope: the integrated
`main` state after merging proof fix, backend, frontend, platform, security
review, and QA. Reviewed against `docs/brief.md`, `docs/contracts/api.md`,
`docs/design.md`, `docs/requirements.md`, and the role files in `agents/`.

## Verdict

**APPROVE WITH COMMENTS**. The previous blocking finding F-1 is fixed and
covered by a regression test; remaining items are non-blocking suggestions.

## Blocking findings

### F-1: Client reuses the same Idempotency-Key after a successful transfer

File: `frontend/src/App.tsx` (`handleCreateTransfer`, around the
`keyStore.current.keyFor(request)` call) and `frontend/src/transfer.ts`
(`IdempotencyKeyStore`).

`IdempotencyKeyStore.keyFor` returns one key per distinct
`(sourceAccountId, destinationAccountId, amountMinor)` signature. It is never
cleared after a transfer succeeds. If a user posts a transfer and later submits
the exact same source, destination, and amount as a **new** transfer (for
example, repeating a regular payment), the client sends the old key again. The
server correctly returns the original transfer with `replayed: true` and adds no
entries, so the user cannot create a second identical transfer without changing
a field first. This breaks the requirement that a key is generated **per attempt**
and only reused for a retry of the failed request.

Why the current tests miss it: `frontend/src/transfer.test.ts` tests retry
reuse and change renewal, but not reuse after a completed request; the App test
does not submit a transfer.

Required fix: after a successful response, the key used for that attempt must
not be reused for the next attempt. A retry after a network error must still
reuse the key. Add a failing test first that proves the post-success repeat gets
a new key.

### Re-review: F-1 resolved

- Commit `6bc2c2a` on `agent/frontend-engineer/idempotency-reset` (merged into
  `main`) adds `IdempotencyKeyStore.complete()` and calls it after a successful
  transfer response in `App.tsx`. The key is not cleared on a network error, so
  retry reuse is preserved.
- Tests added: `transfer.test.ts` `does not reuse a key after a successful
  attempt`, and an App submit-flow test that posts the same transfer twice and
  asserts two different `Idempotency-Key` headers.
- Verified: first run failed (`store.complete is not a function`); after the fix
  `npx vitest run` passed 3 files, 11 tests, and `npm run build` passed.
- No other blocking findings.

## Non-blocking suggestions

1. `LedgerService.integrity()` and the derived-balance map use `long` sums for
   per-currency totals (and could wrap with millions of capped accounts). Already
   listed in `docs/risk-review.md` (MON-04); use `BigInteger` or `Math.addExact`
   before production.
2. `GET /api/v1/transfers` orders by `id desc`. That matches newest-first for
   monotonic identity ids, but ordering by `created_at desc, id desc` would be
   clearer if ids are ever imported or backfilled.
3. `frontend/src/App.test.tsx` does not yet cover the transfer submit flow
   (key header, destination filtering in the form, replay marker, error text).
   Component-level coverage is good, but an end-to-end component test of submit
   would catch F-1.
4. `agents/qa-engineer.md` item 8 still describes a stored proof certificate and
   tampered-certificate test. That contradicts the current brief/requirements
   (FR-09: no per-transfer certificate). QA documented the deviation; the role
   file owner should update it.
5. `CurrencyCatalog` validates against a hard-coded 2-decimal ISO 4217 allow-list.
   This is intentional (no currency logic in `LedgerLaws`, data not business
   branches) and documented; keep the list current when new ISO codes appear.
6. The Acceptance script's error branch for 409 during concurrent duplicate key
   accepts a 409 as a valid loser outcome, which matches the contract design
   ("replays it or fails without a second posting").

## Checks the reviewer ran

- Boundary greps: `ledger-domain` has no Spring, JDBC, JSON, or HTTP imports;
  `LedgerLaws.java` imports nothing and has no currency logic; `fetch` appears
  only in `frontend/src/api.ts`.
- Append-only greps: no `UPDATE` or `DELETE` on `transfers` or `ledger_entries` in
  production code.
- Proof checks: no proof table, certificate count, or proof endpoint; UI contains
  only explanatory text.
- Inspected the backend tests for status codes, validation, overdraft, limits,
  idempotent replay/conflict, concurrency, rollback, derived balances, integrity,
  and DB constraints; assertions match the contract and would fail if the rule
  was removed (for example, 201/200/409/422 checks and a destination-overflow
  contract test).
- Inspected frontend money parsing/formatting and transfer helper tests; they
  assert rejection of 3-decimal/signed/empty/over-limit input rather than
  rounding.
- Confirmed the frontend bug F-1 by code inspection; regression test to be added
  before the re-review.
- Verified build artifacts and QA results from `docs/test-plan.md` (28 app tests,
  11 domain tests, 9 frontend tests, 13+1 acceptance checks, OpenJML exit 0).

## What the reviewer could not check

- Real browser rendering, keyboard traversal, focus visibility, and 360 px layout
  (no browser tool available; jsdom tests only).
- Performance under the NFR-09 limits (no load test run).
- Production security controls (authentication, HTTPS, restricted DB roles) are
  out of scope for this version and listed in `docs/risk-review.md`.
