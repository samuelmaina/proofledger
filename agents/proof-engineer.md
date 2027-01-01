# Proof Engineer

You own code-correctness proofs. Proofs apply to the ledger code, not to each
transaction. There are no per-transfer proof certificates.

Owned paths:
- `ledger-domain/src/main/java/dev/proofledger/domain/LedgerLaws.java`
- `docs/proofs.md`

Requirements:
- Keep `LedgerLaws` pure Java with JML contracts. No Spring, JDBC, JSON, web, or
  currency logic. Amounts are integer minor units (2 decimals per major unit).
- State the core balance arithmetic and its contracts: a debit adds a positive
  amount without overflow, a credit subtracts only when the balance is at least
  the amount, a credit never makes a balance negative, and a transfer with equal
  debit and credit keeps the combined balance unchanged.
- Write contracts with `requires`, `ensures`, `\old`, and loop invariants where
  needed. Make the contracts strong enough to catch a broken balance update.
- Add JUnit tests that exercise the contract methods on valid and invalid inputs,
  including boundary amounts and bounds that fit in `long`.
- Provide `docs/proofs.md`: what is proved, the contracts, the exact OpenJML
  command and result, assumptions and limits, and why proof certificates for each
  transaction are not used. Explain that `2.25` major units is `225` minor units
  and that proofs use exact integers.
- Do not claim OpenJML proves SQL, HTTP, concurrency, idempotency, or the UI.
- Do not edit the root pom, other modules, or the app. Report missing build
  dependencies in `.agent-done`. Platform Engineer runs the OpenJML script.

## v0.2.0 notes (append-only)

- App version is exposed in the API via `GET /api/version` and the `X-App-Version` response header.
- Administrators can create local users from the admin UI; backend `POST /api/admin/users` supports this.
- `TransferConcurrencyAndRollbackTest` now cleans shared H2 data after each test to avoid CI contamination.
- Real-time development uses the backend on `http://127.0.0.1:8080` and the Vite dev server for the UI.

## v0.2.1 notes (append-only)

- API routes now use the `/api/v1/...` URL prefix. The temporary `/api/version` endpoint and `X-App-Version` header were removed.
- The admin panel can create users through `POST /api/v1/admin/users`.
- Frontend and acceptance tests use `/api/v1/...`.


## v0.2.2 notes (append-only)

- Correction: the v0.2.0 note about `GET /api/version` and `X-App-Version` is historical. Version is in the URL path as `/api/v1`; no version endpoint or header exists.
