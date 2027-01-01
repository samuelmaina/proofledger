# ADR 0003: Local token authentication, role authorization, and themed UI

Status: accepted. Date: 2027-01-01.

## Context

The v0.1.0 app had no login. The read-only `/admin` panel and all ledger APIs
were open to anyone who could reach localhost. The owner asked for
authentication, authorization, a modern responsive UI with themes and
animations, Tailwind CSS, and app versioning. The app stays a local test-money
demo with no external identity provider.

## Decision

1. Add local users in a `users` table with `ADMIN` and `USER` roles. Passwords
   are hashed and checked with Spring Security's standard `BCryptPasswordEncoder`
   (strength 10, salted BCrypt format `$2a$...`). No custom password hasher is
   used.
2. Issue standard HS256 JSON Web Tokens with Nimbus JOSE+JWT (`iss`
   `proofledger`, `sub` username, `uid`, `role`, `jti`, `iat`, `exp`), signed with
   a configured server secret of at least 32 bytes. Store only the SHA-256 hash
   of the `jti` in `auth_sessions` with `user_id`, `created_at`, and `expires_at`
   (8 hours). The filter verifies the signature and claims, then checks the
   session row by `jti`. Logout deletes the row, so the JWT is revoked before
   expiry. Expired sessions are rejected and pruned on login.
3. Add public `POST /api/v1/auth/login`, authenticated `GET /api/v1/auth/me` and
   `POST /api/v1/auth/logout`, and `ADMIN`-only `GET/POST /api/v1/admin/users`.
   All other `/api` routes require `Authorization: Bearer <token>` and return
   `401` ProblemDetail with `WWW-Authenticate: Bearer` when missing or invalid.
   `/api/v1/admin/**` returns `403` ProblemDetail for a signed-in `USER`.
4. Seed bootstrap `ADMIN` and `USER` accounts from configuration and
   environment variables (`PROOFLEDGER_ADMIN_PASSWORD`,
   `PROOFLEDGER_DEMO_PASSWORD`), with local-demo defaults only. Startup validates
   password length. The API never returns password hashes or tokens except the
   login token.
5. Enforce auth with one servlet filter before Spring MVC. The filter also adds
   basic security headers (`X-Content-Type-Options`, `X-Frame-Options`,
   `Referrer-Policy`, and a self-only Content-Security-Policy).
6. In the React client, keep the token in browser storage, attach it in the one
   typed API client, show a login screen when unauthenticated, show the signed-in
   user and logout, and hide `/admin` from `USER`. The server remains the
   authority; client checks are only usability.
7. Use Tailwind CSS v4 with the Vite plugin. Keep theme tokens as CSS custom
   properties for light/dark and three accents (`indigo`, `emerald`, `amber`).
   Add motion with CSS transitions and keyframes and respect
   `prefers-reduced-motion`. Use responsive Tailwind layout classes from 360 px
   upward.
8. Version the app as `0.2.0` on release branch `release/v0.2.0` and tag
   `v0.2.0`. The footer/header shows the version from `package.json`.

## Alternatives

- **Spring Security full stack:** rejected for this small local demo. A small
  filter, JDBC stores, and PBKDF2 from the JDK keep the dependency surface small
  and avoid a second security configuration model. Spring Security can replace
  this later without changing the HTTP contract.
- **Opaque random tokens:** considered first, then replaced at the owner's
  request. Standard HS256 JWT with a hashed `jti` session row gives a standard
  token format and still supports logout revocation and expiry.
- **HTTP Basic on every request:** rejected. The password would be sent on each
  call, and logout/expiry would be unclear.
- **Per-user ledger ownership:** rejected for this version. The ledger stays one
  shared test ledger; roles protect admin functions. Per-user data scope is a
  larger domain change.
- **Plain CSS only:** rejected after the owner asked for Tailwind CSS. Tailwind
  v4 with a small custom token layer gives consistent responsive utilities and
  themes without a component library or CDN.

## Consequences

Positive:
- Unauthenticated callers get no ledger data. A `USER` cannot use admin routes.
- Passwords are BCrypt hashes and JWT `jti` values are hashed at rest.
- One visual system with themes, motion, and responsive layout.
- The append-only ledger, money rules, and JML proof contracts are unchanged.

Negative and risks:
- Local-demo bootstrap passwords and the JWT secret are public defaults. Any
  shared or public deployment must set environment secrets, use TLS, and add
  login rate limits. The JWT secret is at least 32 bytes; a short secret fails
  startup.
- Tokens in browser storage are readable by script on the page. The self-only
  Content-Security-Policy and React text rendering reduce risk; a production
  build should consider secure cookies.
- No self-service sign-up, password reset, or account disable UI exists.
- Tailwind CSS adds build-time dependencies and generated CSS; tests still run
  in jsdom and do not replace a real browser check.
