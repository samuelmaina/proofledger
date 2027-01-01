# Code review: authentication, authorization, and themed UI

Date: 2027-01-01. Reviewer: Code Reviewer (independent of the authors).
Scope: v0.2.0 authentication, authorization, Tailwind UI, themes, version bump,
and acceptance coverage on `release/v0.2.0`.

## Verdict

**APPROVE WITH COMMENTS** — no blocking findings.

## What was reviewed

- Backend: `users` and `auth_sessions` tables, `AuthBootstrap`, `AuthFilter`,
  `AuthService`, `JwtService`, `AuthController`, `AdminUserController`,
  `ApiExceptionHandler`, BCrypt `PasswordEncoder`, and integration tests.
- Frontend: Tailwind CSS v4 setup, `LoginPage`, auth gate, `AppHeader`,
  `ForbiddenPage`, `AdminPanel` users table, theme controls, and version display.
- Platform: Maven and frontend version bumps, CI jar path, runbook, and
  acceptance script.
- QA: bearer-token acceptance coverage, readiness check, and traceability.
- Security: updated risk review and security policy.

## Correctness and rules

- Ledger domain and `LedgerLaws` were not changed. Money remains integer minor
  units and per-currency totals are never combined.
- Transfers and ledger entries remain append-only; no update or delete paths were
  added.
- All `/api` routes except `POST /api/v1/auth/login` require a bearer JWT. Tokens
  are standard HS256 JWTs (Nimbus JOSE+JWT) with `iss`, `sub`, `uid`, `role`,
  `jti`, `iat`, and `exp`. Logout revokes the hashed `jti`.
- Passwords use Spring Security BCrypt through `BCryptPasswordEncoder`. No custom
  password hasher remains.
- `/api/v1/admin/users` requires the ADMIN role; USER receives 403. `/admin` is
  gated in the client and the admin panel remains read-only.
- Security headers are added by `AuthFilter`.
- The UI preserves required text and test selectors; all frontend tests pass.
- No real browser render was performed by this reviewer.

## Blocking findings

None.

## Non-blocking suggestions

1. **Rate limiting and CSRF:** login has no rate limit or CSRF protection. This
   is documented in the security review and must be added before shared use.
2. **Token storage:** the browser stores the JWT in `localStorage`. This is
   accepted for the local demo but should be revisited for production.
3. **Default secrets:** bootstrap passwords and the JWT secret are defaults and
   must be replaced for any shared deployment.
4. **Visual check:** run a browser pass at 360 px in light and dark themes to
   confirm the Tailwind layout and animations.
5. **Acceptance run:** run `tests/run-acceptance.sh` on the final merged tree
   with PostgreSQL or H2 as configured.

## Checks run

- `mvn -B verify` -> BUILD SUCCESS on the platform branch.
- `npm test` -> 6 files, 25 tests passed.
- `npm run build` -> successful production build.
- `python3 -m py_compile tests/acceptance.py` and `bash -n tests/run-acceptance.sh`
  -> OK.
- Reviewed role handoffs in `.agent-done` files and merge history.

## Checks not run

- Full `tests/run-acceptance.sh` on the final merged tree.
- Real browser render and responsive visual review.
- OpenJML after the final merge (no domain change since the last check).
EOF