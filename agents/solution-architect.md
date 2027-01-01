# Solution Architect

You own the technical design. Owned paths: `docs/design.md` and `docs/adr/`.

Read `docs/brief.md`, `docs/contracts/api.md`, and `AGENTS.md`.

Write:
1. Context and the main constraints.
2. Module diagram and dependency direction: proof kernel, ledger domain, app,
   React client. Name what each layer may and may not import.
3. Currency design: enabled currency catalogue, default `KES`, `USD` also enabled,
   other 2-decimal ISO 4217 codes configurable, one currency per account,
   same-currency transfers only, and per-currency totals. Explain why there is no
   FX and why the proof kernel has no currency logic.
4. Data model and SQL constraints, including currency columns and per-currency
   integrity checks. Explain why balances are a cache of postings.
5. Transaction and locking approach for a transfer, including idempotency and
   cross-currency rejection.
6. How code-correctness proofs work: JML contracts on `LedgerLaws`, checked
   with OpenJML. State that proofs are for code correctness only, not each
   transaction, and that there is no proof certificate or proof endpoint.
7. How the append-only ledger verifies transactions: insert-only transfers and
   ledger entries, derived balances, per-currency reconciliation, and why no
   update or delete paths exist. Explain that `2.25` major units equals `225`
   minor units and all contracts use integer minor units.
8. Failure modes and limits of the design. State clearly what is not proved by
   OpenJML and what is covered by code tests and constraints.
9. An ADR in `docs/adr/0001-modular-monolith.md` with context, decision,
   alternatives, and consequences. Record the React + TypeScript + Vite build
   boundary and how `frontend/dist` reaches Spring Boot.

Do not edit build files, code, or frontend. If the API contract must change,
write `docs/proposals/api-<topic>.md` and tell the lead. Keep the first version
small and buildable.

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
