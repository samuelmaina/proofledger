# Delivery plan

Owner: Delivery Lead. Keep this file short and current.

## Goal

A small, testable full-stack ledger where every transfer carries a checkable
proof, the balance rules are embedded in code, and the core has no framework
dependencies.

## Roles

| Agent | First task | Branch | Handoff |
|---|---|---|---|
| Requirements Analyst | Requirements and acceptance criteria | `agent/requirements-analyst/requirements` | `docs/requirements.md` |
| Solution Architect | Design and first ADR | `agent/solution-architect/design` | `docs/design.md`, `docs/adr/0001-modular-monolith.md` |
| Proof Engineer | JML contracts and code-correctness notes | `agent/proof-engineer/jml-contracts` | `LedgerLaws.java`, `docs/proofs.md` |
| Backend Engineer | Ledger domain, append-only REST API, database | `agent/backend-engineer/ledger-app` | `ledger-domain/`, `app/` |
| Frontend Engineer | React web client | `agent/frontend-engineer/web-client` | `frontend/` |
| Security and Compliance Reviewer | Threat and claim review | `agent/security-compliance-reviewer/risk-review` | `docs/risk-review.md`, `SECURITY.md` |
| Platform Engineer | Build, OpenJML script, CI, runbook | `agent/platform-engineer/build` | root build files, `scripts/`, `docs/runbook.md` |
| QA Engineer | Acceptance tests against the merged app | after integration | `tests/`, `docs/test-plan.md` |
| Code Reviewer | Independent code review | after integration | `docs/reviews/` |

## Gates

1. Requirements and design are written and consistent with `docs/brief.md`.
2. Each module passes its own tests.
3. The integrated build passes `mvn -B verify`.
4. OpenJML results are recorded, including any obligations it could not prove.
5. QA acceptance checks pass on the merged app.
6. Code Reviewer verdict is APPROVE or APPROVE WITH COMMENTS with no blocking item.
7. Security risks are listed with a clear local-demo or production status.

## Status

- [x] Scope brief and API contract written by the lead.
- [x] Requirements merged (`docs/requirements.md`).
- [x] Design merged (`docs/design.md`, `docs/adr/0001-modular-monolith.md`).
- [x] JML contracts and OpenJML checks merged. OpenJML 21.0.30 found 3 failures in
      the first `conservation` contract, the precondition was fixed, and the rerun
      exits 0 (recorded in `docs/proofs.md`).
- [x] Backend merged with append-only ledger, derived balances, constraints, and
      idempotency.
- [x] Frontend merged (React + TypeScript + Vite, Vitest).
- [x] Platform and OpenJML checks merged (Maven builds and copies `frontend/dist`,
      CI workflow, runbook, `.tools/openjml` used locally).
- [x] Security review merged (`docs/risk-review.md`, `SECURITY.md`).
- [x] Acceptance tests and code review complete. QA: 13 + 1 acceptance checks
      pass and invalid-config startup fails as required. Code Reviewer:
      APPROVE WITH COMMENTS after the F-1 client idempotency-key bug was fixed
      and covered by regression tests.
- [x] Read-only admin panel added at `/admin`: FR-16, design section 10 and ADR
      0002, backend `/admin` forward, frontend admin panel, security OPS-08,
      QA `T-FR16` (with H2 acceptance script overrides fixed), and Code Reviewer
      APPROVE WITH COMMENTS (`docs/reviews/admin-panel-review.md`).
      Verified on the integrated tree: 11 domain + 29 app tests, 15 frontend
      tests, and acceptance 14 + 1 + invalid config PASS.
- [x] v0.2.0 authentication and authorization: local users, BCrypt passwords,
      standard HS256 JWT, hashed jti sessions, bearer auth, ADMIN role checks,
      themed responsive UI, and version display. Verified on the integrated tree:
      11 domain + 43 app tests, 25 frontend tests, and acceptance T-FR17/T-FR18.
      Code Reviewer: APPROVE WITH COMMENTS (`docs/reviews/auth-ui-review.md`).
- [x] API URL versioning and admin user creation: all API routes moved to `/api/v1/...`,
      frontend and tests updated, and ADMIN can create users from `/admin`.


## Final integration note

What works: local test-money ledger with `KES` default and `USD` enabled, extra
2-decimal ISO 4217 currencies through configuration, same-currency transfers,
strict `Idempotency-Key` replay/conflict handling, append-only entries, derived
balances, per-currency integrity, a React client served by Spring Boot, a
read-only `/admin` panel using existing GET endpoints, and OpenJML
code-correctness checks on `LedgerLaws`.

What was checked: `mvn -B verify`, `npm test`, `npm run build`,
`tests/run-acceptance.sh`, and `scripts/verify-openjml.sh` (OpenJML 21.0.30
in `.tools/openjml`). Results are recorded in `docs/test-plan.md`,
`docs/proofs.md`, and `docs/reviews/integration-review.md`.

What was not checked: real browser rendering and accessibility by a human,
performance under NFR-09 limits, and production controls (TLS, CSRF, rate
limits, restricted DB roles, backups). Those gaps are listed in
`docs/risk-review.md` and `SECURITY.md`.

Release workflow: local changes are collected on a versioned release branch
(`release/v0.2.0`) from role branches after QA and Code Reviewer approval, then
merged to `main` by pull request and tagged `v0.2.0`. `main` holds released work
only. See `docs/workflow.md`.

Open items: real browser visual review; rate limiting and CSRF protection;
account lockout and audit logging; and production database hardening.
