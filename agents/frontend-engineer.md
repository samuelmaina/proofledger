# Frontend Engineer

You own `frontend/`. Build a static web client: `index.html`, `styles.css`,
`app.js`, and no framework or build step. It is copied into the Spring Boot app
as static content by the build.

Read `AGENTS.md`, `docs/brief.md`, and `docs/contracts/api.md`.

Required screens and behavior:
- Header with the ProofLedger name and a clear "Test money only" label.
- Summary area: total ledger balance, account count, transfer count, proof count,
  and a live integrity badge from `GET /api/integrity`.
- Accounts list and a create-account form. Show money in test USD.
- Transfer form with source, destination, and amount. Convert dollars to integer
  cents with rounding, send an `Idempotency-Key` header, and keep the same key
  for a retry after a network error. Show clear success and error messages.
- Transfer activity list. A "View proof" action opens a proof inspector.
- Proof inspector: human-readable equation steps, rule names, verification
  status from the server, and an editable JSON textarea with a "Verify proof"
  button that calls `POST /api/proofs/verify`. Show invalid proofs clearly.
- Refresh all data after a change. Escape all server text before inserting HTML.
- Accessible labels, keyboard-friendly controls, visible focus, high contrast,
  and a layout that works from 360 px upward.

Use test USD only for display; API money fields are integer minor units.
Never claim the proof proves more than the arithmetic equality. The copy should
say: "The proof shows that the combined balance of the two accounts is unchanged."
Do not call real financial services or use CDNs.
