# Code review: read-only admin panel

Date: 2027-01-01. Reviewer: Code Reviewer (independent of the authors).
Scope: integrated admin panel change from `main` (`004fc63`) to the reviewed
branch, including requirements, design, backend route, frontend panel, security
review, and QA checks.

## Verdict

**APPROVE WITH COMMENTS** — no blocking findings.

## What was reviewed

- `app/.../controller/SpaController.java`: maps `GET /admin` and `GET /admin/` to
  a forward to `/index.html`. No REST write endpoint, SQL, or ledger path added.
- `app/.../ProofLedgerIntegrationTest.java`: asserts both admin paths return 200
  and forward to `/index.html`.
- `frontend/src/App.tsx`: selects `AdminPanel` for `/admin` and keeps the
  existing ledger client for other paths; adds an Admin panel link.
- `frontend/src/AdminPanel.tsx`: read-only integrity, per-currency totals (never
  combined), enabled currencies, accounts table, and transfers table with both
  DEBIT and CREDIT entries. All calls use the existing typed API client.
- `frontend/src/AdminPanel.test.tsx`: route rendering, integrity failure state,
  refresh behavior, ledger-to-admin link, GET-only calls, no forms, no proof
  calls, separate currency totals, and account/entry details.
- `tests/acceptance.py` and `tests/run-acceptance.sh`: packaged app `/admin` shell
  and bundle markers are checked; H2 driver/user/password overrides were fixed
  after the PostgreSQL default switch.
- Docs: FR-16, design section 10, ADR 0002, runbook admin URL/check, OPS-08 and
  SECURITY.md login gap, test-plan trace and recorded results.

## Correctness and rules

- Money display uses `formatMinor` with 2 decimal places and never combines
  totals from different currencies.
- Admin panel has no forms, no create/update/delete controls, and no proof
  endpoint calls. Grep check found no `dangerouslySetInnerHTML`, POST/PUT/DELETE
  method strings, or proof path in `AdminPanel.tsx`.
- `SpaController` only forwards reads and adds no ledger or database change.
- Existing ledger domain, `LedgerLaws`, schema, schema constraints, and API
  contract are unchanged in this diff.
- Tests would fail if the admin route, read-only behavior, or per-currency
  display were broken: the backend test failed 404 before the forward existed,
  the acceptance test failed against the old jar, and AdminPanel tests failed
  before the panel and link existed.

## Blocking findings

None.

## Non-blocking suggestions

1. **Real browser pass:** QA used jsdom and HTTP checks only. A human should still
   open `/admin` in a browser once to check layout, keyboard focus order, and
   360 px width. This is already listed in `docs/test-plan.md`.
2. **Local-demo access:** `/admin` has no login and shows all test-money ledger
   data on localhost. This is correctly marked as accepted only for the local
   demo in OPS-08 and `SECURITY.md`; protect `/admin` with authentication and
   authorization before any shared-host or public use.
3. **Large ledgers:** the panel loads all transfer details for inspection. Fine
   for local demo scale; add paging or limits before larger use.
4. **Pre-existing stale H2 wording:** some older docs still mention H2 where the
   runtime now defaults to PostgreSQL. This is outside the admin panel diff and
   should be cleaned separately by the owning roles.

## Checks run

- `git diff --check main...HEAD` -> `DIFF_CHECK_OK`.
- Read-only grep on `frontend/src/AdminPanel.tsx` -> `READ_ONLY_GREP_OK`.
- Grep on `SpaController.java` for update/delete -> `SPA_READ_ONLY_OK`.
- `git diff --name-only main...HEAD -- app/src/main app/src/test ledger-domain`
  shows only `SpaController.java` and `ProofLedgerIntegrationTest.java`.
- QA evidence on the same reviewed tree: `mvn -B verify` passed 11 domain + 29
  app tests; `npm test` passed 4 files / 15 tests; `tests/run-acceptance.sh`
  passed 14 default checks (including `T-FR16`), 1 extra-currency check, and the
  invalid-config startup check (`ACCEPTANCE RESULT: PASS`).
- Not checked by this reviewer: a real browser render and PostgreSQL packaged
  acceptance run after the final merge; those remain for integration checks.
