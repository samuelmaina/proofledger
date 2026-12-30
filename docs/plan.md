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
- [ ] Requirements merged.
- [ ] Design merged.
- [ ] JML contracts and OpenJML checks merged.
- [ ] Backend merged with append-only ledger and idempotency.
- [ ] Frontend merged.
- [ ] Platform and OpenJML checks merged.
- [ ] Acceptance tests and code review complete.
