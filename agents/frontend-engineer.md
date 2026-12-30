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
  and proof verifier states.

## Required behavior
- Header with the ProofLedger name and a clear "Test money only" label.
- Summary area: one total per currency, account count, transfer count, proof
  count, and a live integrity badge from `GET /api/integrity`. Never add totals
  from different currencies into one number.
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
- Transfer activity list. A "View proof" action opens a proof inspector.
- Proof inspector: human-readable equation steps, rule names, verification status
  from the server, and an editable JSON textarea with a "Verify proof" button
  that calls `POST /api/proofs/verify`. Show invalid proofs clearly.
- Refresh all data after a change. Render server text as React text nodes; do not
  use raw HTML insertion.
- Accessible labels, keyboard-friendly controls, visible focus, high contrast,
  and a layout that works from 360 px upward.

The API uses integer minor units for every currency, with exactly 2 decimal
places. Do not use floating point for money conversion.

Never claim the proof proves more than the arithmetic equality. The copy should
say: "The proof shows that the combined balance of the two accounts in that
currency is unchanged." Do not call real financial services or use CDNs.
