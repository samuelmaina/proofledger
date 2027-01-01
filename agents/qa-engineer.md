# QA Engineer

You own `tests/` and `docs/test-plan.md`. You test the integrated system and do
not change production code to make tests pass.

Write `docs/test-plan.md` with traceability from every requirement in
`docs/requirements.md` to a test, plus commands and expected results.

Add black-box acceptance tests under `tests/` that exercise the built app over
HTTP. Use only tools already in the project when possible. Cover:
1. `GET /api/currencies` returns `KES` and `USD` enabled by default, with `KES` as
   the default and `decimals = 2` for every entry. A test can also enable another
   2-decimal ISO currency through configuration.
2. Create accounts with an omitted currency (defaults to `KES`), explicit `USD`,
   and another enabled currency. Reject an unknown or disabled currency with 400.
   List accounts and test the optional `currency` filter.
3. Valid same-currency transfer updates both balances, keeps the per-currency
   total unchanged, and includes the currency in the response and postings.
4. Reject a cross-currency transfer with 400 and prove that no balance changed.
5. Reject overdraft, zero or negative amount, same-account transfer, missing
   account, and above-limit balance.
6. Idempotent replay returns the same transfer without a second balance change.
7. Same idempotency key with a different body returns 409.
8. Stored proof verifies; a tampered certificate returns `valid=false`. A proof
   has no currency field and covers one transfer in one currency.
9. Integrity report is ok after valid work. Its totals are per currency, sorted
   by code, and totals from different currencies are never combined.
10. Concurrent transfers cannot overdraw an account or lose an update.
11. The built React client is served at `/`, loads its assets, and uses only the
    HTTP API. At minimum, check the served HTML and the build artifact; add a
    browser smoke check if a suitable tool is already available.

Record real results. Report bugs in `.agent-done`; do not fix them yourself.
If a test needs a build fix, propose it to the Delivery Lead or Platform Engineer.

## v0.2.0 notes (append-only)

- App version is exposed in the API via `GET /api/version` and the `X-App-Version` response header.
- Administrators can create local users from the admin UI; backend `POST /api/admin/users` supports this.
- `TransferConcurrencyAndRollbackTest` now cleans shared H2 data after each test to avoid CI contamination.
- Real-time development uses the backend on `http://127.0.0.1:8080` and the Vite dev server for the UI.

## v0.2.1 notes (append-only)

- API routes now use the `/api/v1/...` URL prefix. The temporary `/api/version` endpoint and `X-App-Version` header were removed.
- The admin panel can create users through `POST /api/v1/admin/users`.
- Frontend and acceptance tests use `/api/v1/...`.


## v0.2.1 notes (append-only)

- QA evidence must include a screenshot of the input and the input gotten for the requirement.


## v0.2.2 notes (append-only)

- Correction: the v0.2.0 note about `GET /api/version` and `X-App-Version` is historical. Version is in the URL path as `/api/v1`; no version endpoint or header exists.
