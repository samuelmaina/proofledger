# ProofLedger agent rules

This repository is built by a small software team. A human owner gives the goal.
The Delivery Lead coordinates. Each specialist role has one instruction file in
`agents/` and owns a fixed set of paths.

## Non-negotiables

1. Use test money only. Do not connect to banks, payment rails, or real customer data.
2. Money is an integer number of minor units. No floating point for money.
3. Every transfer must keep these rules true:
   - the sum of all balances equals the sum of all opening balances;
   - every account balance is derived from its opening balance and postings;
   - a credit never makes its account balance negative;
   - every posted transfer has debit total equal to credit total.
4. The proof kernel and ledger domain have no Spring or database imports.
5. Production rules live in code, not only in documents. Add a test for each rule.
6. Never weaken a proof check, a test, or a database constraint to make a check pass.
7. Do not edit another role's owned paths. Write a proposal in `docs/proposals/` instead.
8. Never commit to `main`. Work in your own worktree and branch.
9. Do not claim a check passed unless you ran it and saw the result.

## Reading order for every agent

1. `AGENTS.md`
2. Your file in `agents/`
3. `docs/brief.md`
4. `docs/contracts/` files that touch your work
5. `docs/workflow.md` for Git and handoff rules

## Current roles

| Role | File | Owned paths |
|---|---|---|
| Delivery Lead | `agents/delivery-lead.md` | `docs/plan.md`, integration merges |
| Requirements Analyst | `agents/requirements-analyst.md` | `docs/requirements.md` |
| Solution Architect | `agents/solution-architect.md` | `docs/design.md`, `docs/adr/` |
| Proof Engineer | `agents/proof-engineer.md` | `proof-kernel/`, `docs/proofs.md` |
| Backend Engineer | `agents/backend-engineer.md` | `ledger-domain/`, `app/` |
| Frontend Engineer | `agents/frontend-engineer.md` | `frontend/` |
| QA Engineer | `agents/qa-engineer.md` | `tests/`, `docs/test-plan.md` |
| Security and Compliance Reviewer | `agents/security-compliance-reviewer.md` | `docs/risk-review.md`, `SECURITY.md` |
| Platform Engineer | `agents/platform-engineer.md` | root build files, `scripts/`, `.github/`, `docs/runbook.md` |
| Code Reviewer | `agents/code-reviewer.md` | `docs/reviews/` |

## When you finish your task

1. Run the smallest useful check for your change.
2. Commit your change on your branch with a short message that says why.
3. Write `.agent-done` in your worktree with your branch, commit, checks, and open questions.
4. Do not merge your branch. The Delivery Lead merges after review.
