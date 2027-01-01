# ProofLedger agent rules

This repository is built by a small software team. A human owner gives the goal.
The Delivery Lead coordinates. Each specialist role has one instruction file in
`agents/` and owns a fixed set of paths.

## Non-negotiables

1. Use test money only. Do not connect to banks, payment rails, or real customer data.
2. Money is an integer number of minor units. No floating point for money.
3. Every enabled currency uses exactly 2 decimal places: 100 minor units equal 1 major unit. `KES` is the default currency; `USD` is also enabled by default. Other valid ISO 4217 currencies with 2 decimal places can be enabled through configuration.
4. Each account has one currency. A transfer is allowed only between accounts with the same currency. Reject a cross-currency transfer. There is no foreign exchange in the first version.
5. Every transfer must keep these rules true:
   - for each currency, the sum of balances equals the sum of opening balances of accounts in that currency;
   - totals in different currencies are never added or compared;
   - every account balance is derived from its opening balance and postings;
   - a credit never makes its account balance negative;
   - every posted transfer has debit total equal to credit total;
   - transfers and ledger entries are append-only, with no update or delete paths;
   - every account balance equals its opening balance plus its ledger entries.
6. The ledger domain has no Spring, JDBC, JSON, or HTTP imports. Core balance arithmetic in `LedgerLaws` has no framework or currency logic. It carries JML contracts checked with OpenJML. Proofs apply to code correctness, not to each transaction.
7. Production rules live in code, not only in documents. Add a test for each rule.
8. Never weaken a proof check, a test, or a database constraint to make a check pass.
9. Do not edit another role's owned paths. Write a proposal in `docs/proposals/` instead.
10. Never commit to `main`. Work in your own worktree and branch.
11. Do not claim a check passed unless you ran it and saw the result.

## Test-first rule (strict)

The owner works test-first in code and check-first in non-code work. This is not optional.

- **Production code:** write one failing test or proof obligation first. Run it and see it fail. Write the smallest code that makes it pass. Refactor with the test green. Do not add production code that no failing test asked for.
- **Bug fix:** reproduce the bug with a failing test first. Then fix it.
- **Proof code:** add a false claim, a gap in a chain, or another counterexample first. Confirm that the checker rejects it. Then add the rule that makes the valid case pass.
- **Database:** add the constraint and a test that a bad row is rejected before the happy path.
- **Non-code work:** write the checklist, question, or falsifiable claim first. A requirement needs an acceptance test. A design needs a failure mode. A review needs a question that could fail. A runbook needs a command with an expected result. Then write the document and show the evidence.
- **Every handoff:** list the first failing test or check, the command that showed it fail, and the command that showed it pass. If no test was possible, say why.
- **Every reviewer:** reject work with no test-first evidence or with tests that would pass when the rule is broken.

## Reading order for every agent

1. `AGENTS.md`
2. Your file in `agents/`
3. `docs/brief.md`
4. `docs/contracts/` files that touch your work
5. `docs/workflow.md` for Git and handoff rules

## Current roles

| Role | File | Owned paths | Description |
|---|---|---|---|
| Delivery Lead | `agents/delivery-lead.md` | `README.md`, `docs/plan.md`, integration merges | Coordinates the team, plans work, and merges approved changes. |
| Requirements Analyst | `agents/requirements-analyst.md` | `docs/requirements.md` | Turns the product brief into clear requirements and acceptance criteria. |
| Solution Architect | `agents/solution-architect.md` | `docs/design.md`, `docs/adr/` | Designs modules, data model, and architecture decisions. |
| Proof Engineer | `agents/proof-engineer.md` | `LedgerLaws.java`, `docs/proofs.md` | Writes and checks JML contracts for core balance math. |
| Backend Engineer | `agents/backend-engineer.md` | `ledger-domain/` (except `LedgerLaws.java`), `app/` | Builds ledger rules, REST API, database, and transactions. |
| Frontend Engineer | `agents/frontend-engineer.md` | `frontend/` | Builds the React client and user interface. |
| QA Engineer | `agents/qa-engineer.md` | `tests/`, `docs/test-plan.md` | Writes and runs acceptance and traceability tests. |
| Security and Compliance Reviewer | `agents/security-compliance-reviewer.md` | `docs/risk-review.md`, `SECURITY.md` | Reviews risks, security gaps, and claim accuracy. |
| Platform Engineer | `agents/platform-engineer.md` | root build files, `scripts/`, `.github/`, `docs/runbook.md` | Maintains build, CI, scripts, and runbook. |
| Code Reviewer | `agents/code-reviewer.md` | `docs/reviews/` | Reviews code independently and records findings. |

## When you finish your task

1. Run the smallest useful check for your change. Show the test-first evidence in `.agent-done`.
2. Commit your change on your branch with a short message that says why.
3. Write `.agent-done` in your worktree with your branch, commit, checks, and open questions.
4. Do not merge your branch. The Delivery Lead merges after review.

## v0.2.1 notes (append-only)

- API routes use `/api/v1/...`.
- Admin user creation is available from the admin panel.
