# Frontend Engineer

You own `frontend/`. Build the web client with **React, TypeScript, and Vite**.
The browser talks only to the HTTP API. Spring Boot serves the built files from
`frontend/dist` as static content.

Read `AGENTS.md`, `docs/brief.md`, `docs/contracts/api.md`, and `docs/design.md`.

## Stack rules
- Use React function components and hooks with strict TypeScript.
- Put HTTP calls in one typed API client module. Components do not call `fetch`
  directly.
- No server-side rendering, no CDN, and no direct database access.
- Do not commit `node_modules/`, `frontend/dist/`, or Vite cache files.
- Use Vitest and React Testing Library for money parsing, destination filtering,
  idempotency key handling, and integrity states.

## Required behavior
- Header with the ProofLedger name and a clear "Test money only" label.
- Summary area: one total per currency, account count, transfer count, and a live
  integrity badge from `GET /api/integrity`. Never add totals from different
  currencies into one number.
- Load enabled currencies from `GET /api/currencies`. The account form defaults
  to `defaultCurrency` (`KES`) and also offers `USD` and any other enabled
  currency.
- Accounts list and a create-account form. Show every amount with exactly 2
  decimal places: `KES` as `KSh`, `USD` as `$`, and other enabled currencies with
  their ISO code.
- Parse major-unit input to integer minor units **without floating point**.
  Accept at most 2 decimal places. Reject empty, signed, non-numeric, or
  3-decimal input instead of rounding it silently. Send integers to the API.
- Transfer form with source, destination, and amount. Offer only destination
  accounts in the same currency as the selected source. Never offer or send a
  cross-currency transfer. Generate an `Idempotency-Key` per attempt, send it as
  a header, and keep the same key for a retry after a network error. Use a new
  key when the user changes the request.
- Transfer activity list. Show the two ledger entries for a transfer: one DEBIT
  to destination and one CREDIT to source. Mark replayed responses clearly.
- Verification view: show that the transaction is recorded in the append-only
  ledger and that integrity is derived from opening balances plus ledger entries.
  There is no per-transfer proof certificate and no proof inspector. Do not
  call proof endpoints.
- Refresh all data after a change. Render server text as React text nodes; do not
  use raw HTML insertion.
- Accessible labels, keyboard-friendly controls, visible focus, high contrast,
  and a layout that works from 360 px upward.

The API uses integer minor units for every currency, with exactly 2 decimal
places. Do not use floating point for money conversion.

Never claim a proof certificate for a transaction. The copy should say: "Core
balance math is checked with JML contracts and OpenJML. Each transaction is
verified from the append-only ledger." Do not call real financial services or use
CDNs.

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
