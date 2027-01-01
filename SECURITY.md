# Security policy (first version)

ProofLedger is a **test-money demo** for local learning and review. It is not
ready for real money, customer data, or public deployment. Do not connect it to
banks, payment rails, or real customer data.

## Reporting

This is a personal demo project with no security team or bug bounty. Report a
problem by opening an issue in the repository without including secrets or
customer data.

## What is enforced in this version

- App binds to `127.0.0.1` by default; no external calls at run time; no CDN.
- Money is integer minor units; all enabled currencies have exactly 2 decimals;
  no floating point for money; input with more than 2 decimals is rejected.
- One currency per account; cross-currency transfers and disabled/unknown
  currencies are rejected with 400; no foreign exchange.
- Transfers are validated server-side, locked in ascending account id order in
  one transaction, and checked against derived balances and limits.
- `Idempotency-Key` is required and unique; replay returns the original transfer
  without double posting; conflicting reuse returns 409; concurrent duplicate
  retry posts once.
- `transfers` and `ledger_entries` are append-only in code: no update or delete
  statement, repository method, or endpoint exists. Integrity recomputes derived
  balances, journal rules, and per-currency totals.
- API errors use `ProblemDetail` without stack traces or SQL details.
- The React client renders server text as text nodes and does not use raw HTML
  insertion or proof endpoints.
- The admin panel at `/admin` uses GET endpoints for ledger data and
  `POST /api/v1/admin/users` for ADMIN user creation. It has no ledger mutation
  controls or proof calls, and shows the test-money and local notices.
- Local authentication uses BCrypt password hashes, standard HS256 JWT bearer
  tokens with hashed `jti` revocation rows, an 8-hour expiry, and logout. Every
  `/api/v1` route except `POST /api/v1/v1/auth/login` requires a bearer token;
  `/api/v1/v1/admin/**` requires the ADMIN role. Security headers are added to API
  responses.
- No production secrets are stored in the repository; default demo credentials and
  the JWT secret must be replaced through environment variables. No CI secrets
  are used.

## What is not provided

- No transport security (plain HTTP on localhost).
- No CSRF protection, rate limits, request quotas, or request size limits.
- No account lockout or password reset.
- No database-level permissions restricting the app user to INSERT/SELECT on
  append-only tables; the local H2 file can be edited by the local operator.
- No backups, restore procedure, audit log, or monitoring.
- No legal or regulatory certification; no compliance claim.
- No security proof. OpenJML checks only the stated JML contracts on
  `LedgerLaws` over integer minor units. It does not prove SQL, HTTP,
  concurrency, idempotency, security, or the React client.

## Required before real-money or public deployment

1. Keep the JWT and role checks. Add HTTPS, secure headers in production,
   CSRF protection, rate limits, request size limits, account lockout, and audit
   logging.
2. A production database, restricted roles (only INSERT/SELECT on `transfers`
   and `ledger_entries`), backups, and tested restore.
3. Rate limiting, request size limits, and monitoring/alerting.
4. Exact `BigInteger` totals, idempotency-key retention, and CI action pinning
   plus dependency/vulnerability scanning.
5. Qualified security, legal, and compliance review for the target market.

See `docs/risk-review.md` for the full threat list with severity, status, and
mitigations.

## Dependencies and artifacts

- Frontend dependencies install with `npm ci` from the committed
  `frontend/package-lock.json`.
- Build output (`target/`, `frontend/dist/`, `node_modules/`, `.vite/`),
  local data (`data/`), tools (`.tools/`), worktrees (`.worktrees/`), and agent
  logs (`.agent-runs/`) are ignored by Git.
