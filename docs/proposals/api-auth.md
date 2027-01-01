# Proposal: API authentication and authorization (accepted)

Status: accepted by the Solution Architect for release `v0.2.0`.

## Problem

All `/api` routes and `/admin` are open. The owner asked for authentication and
authorization. The ledger needs a clear boundary without changing money rules
or append-only behavior.

## Proposal

- Add `POST /api/auth/login`, `GET /api/auth/me`, `POST /api/auth/logout`.
- Login returns a standard HS256 JWT (Nimbus JOSE+JWT) signed with a configured
  secret. Passwords are hashed and verified with Spring Security's BCrypt
  encoder. Logout revokes the JWT `jti` through a hashed session row.
- Require `Authorization: Bearer <jwt>` on every `/api` route except login.
- Add roles `ADMIN` and `USER`, seeded from configuration.
- Add `GET /api/admin/users` and `POST /api/admin/users` for `ADMIN` only.
- Keep all ledger endpoint shapes unchanged.
- Return standard ProblemDetail for `401` (missing/invalid credentials or token),
  `403` (role denied), and `409` (duplicate username).
- Keep `/admin` static HTML public so the client can load and show login or
  forbidden states; all data stays behind the authenticated API.

## Acceptance check

`AuthIntegrationTest` must fail before the filter and endpoints exist: an
unauthenticated `GET /api/accounts` returns `200` instead of `401`, and `USER`
can call admin routes instead of getting `403`. `tests/acceptance.py` covers
login, logout, role denial, and unauthenticated access over HTTP.

## Risks

Bootstrap default passwords are for local demo only. Shared deployment needs
environment secrets, TLS, and rate limits. Tokens in browser storage are a
local-demo choice documented in `SECURITY.md`.
