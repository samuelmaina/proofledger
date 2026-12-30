# ProofLedger

### A fintech ledger that proves its own math.

[![Built in public](https://img.shields.io/badge/built%20in%20public-yes-0f766e)](https://github.com/samuelmaina/proofledger/pulls?q=is%3Apr)
[![Status](https://img.shields.io/badge/status-early%20design-f59e0b)](docs/plan.md)
[![PRs](https://img.shields.io/badge/workflow-pull%20requests-2563eb)](https://github.com/samuelmaina/proofledger/pulls?q=is%3Apr)

ProofLedger is a small multi-currency fintech ledger built in public. Every
transfer will carry a machine-checkable proof that the combined balance of its
two accounts, in one currency, does not change. The ledger rules will live in
code, not only in a document.

> **Status: early design.** There is no application code yet. The product brief,
> API contract, team roles, Git workflow, and strict test-first rule are in place.
> This README will grow with the build.

## The idea

A transfer adds money to one account and removes the same amount from another
account in the same currency. That sounds simple. The interesting part is showing
that it stays true after every change.

```text
total_after = ((total_before + amount) + -amount)
            = (total_before + (amount + -amount))
            = (total_before + 0)
            = total_before
```

Each transfer will get a proof certificate with that claim and its steps, stated
in the minor units of one currency. The source and destination must share that
currency, so the proof needs no exchange rate. Cross-currency transfers are
rejected. A small independent checker will verify the certificate. A proof is
accepted only when every step is justified and the steps connect the claim's left
side to its right side.

The checker proves linear equalities over whole numbers. It does **not** prove
every ledger rule. Overdraft checks, access control, and database rules need their
own guards and tests. The project will state those limits plainly.

## What makes it interesting

| Idea | How it shows up |
|---|---|
| **Proofs in the code** | A pure Java proof checker with exact whole-number arithmetic. No framework or database in the proof core. |
| **Rules with teeth** | Core balance rules in plain Java with embedded JML contracts, checked with OpenJML where the tool can prove them. |
| **Multi-currency without shortcuts** | `KES` is the default, `USD` is also enabled, and other 2-decimal ISO currencies can be enabled. One currency per account, no cross-currency transfers, and no hidden exchange rates. |
| **Clean boundaries** | The proof core knows nothing about accounts or currencies. The ledger domain knows nothing about HTTP or SQL. Spring Boot sits at the edge. |
| **A typed React client** | The web client uses React and TypeScript, built with Vite. It talks only to the HTTP API and never mixes totals from different currencies. |
| **A real team workflow** | Ten documented team roles, separate Git branches, small pull requests, independent QA and code review. |
| **Test-first discipline** | Failing test first for code. Falsifiable check first for docs, design, and reviews. |

## Planned architecture

```text
┌─────────────────────────────────────────────┐
│  Web client: React + TypeScript + Vite      │
└─────────────────────┬───────────────────────┘
                      │ HTTP / JSON
┌─────────────────────▼───────────────────────┐
│  app: Spring Boot, REST, JDBC, H2           │
└─────────────────────┬───────────────────────┘
                      │ plain Java calls
┌─────────────────────▼───────────────────────┐
│  ledger-domain: transfers, postings, rules  │
└─────────────────────┬───────────────────────┘
                      │ plain Java calls
┌─────────────────────▼───────────────────────┐
│  proof-kernel: expressions, proof checker   │
└─────────────────────────────────────────────┘
```

Dependencies point one way. The proof core has no Spring, JSON, JDBC, web, or
currency imports. The ledger domain has no framework imports. The web client
talks only to the HTTP API. Spring Boot serves the built React files as static
content; it does not render React on the server.

## Planned ledger rules

Money is stored as whole minor units. Every enabled currency uses exactly 2
decimal places: 100 minor units equal 1 major unit. No floating point.

- Each account has one currency. `KES` is the default; `USD` is also enabled by
  default. Other valid ISO 4217 currencies with 2 decimal places can be enabled
  through configuration.
- For every currency, the sum of balances equals the sum of opening balances of
  accounts in that currency. Totals in different currencies are never added.
- Both accounts of a transfer must use the same currency. Cross-currency
  transfers are rejected; there is no foreign exchange in the first version.
- Each account balance equals its opening balance plus its postings.
- A posted transfer has two postings in one currency for the same positive
  amount: one debit and one credit.
- A credit cannot make an account balance negative.
- A transfer commits its balance changes, postings, and proof together, or not
  at all.
- A retry with the same idempotency key returns the same transfer. It does not
  post twice.

The planned API and its exact request and response shapes, including the
currency list, are in [docs/contracts/api.md](docs/contracts/api.md).

## Roadmap

- [x] Product brief and API contract
- [x] Team roles, ownership, and Git workflow
- [x] Strict test-first rule
- [x] Public README
- [x] 2-decimal multi-currency rules: `KES` default, `USD` enabled, other enabled ISO currencies, no cross-currency transfers
- [x] React + TypeScript frontend stack and currency-aware team briefs
- [ ] Requirements Analyst PR: testable requirements and acceptance criteria
- [ ] Solution Architect PR: design, data model, and first architecture decision
- [ ] Proof Engineer PR: proof kernel and its limits
- [ ] Backend Engineer PR: ledger rules, API, storage, and integration tests
- [ ] Frontend Engineer PR: React and TypeScript client for accounts, transfers, per-currency integrity, and the proof inspector
- [ ] Platform Engineer PR: build, OpenJML check script, and run guide
- [ ] QA PR: acceptance tests against the merged app
- [ ] Code Reviewer PR: independent review notes and fixes

## How the team works

```text
You (product owner)
└── Delivery Lead
    ├── Requirements Analyst
    ├── Solution Architect
    │   ├── Proof Engineer
    │   ├── Backend Engineer
    │   └── Frontend Engineer
    ├── Platform Engineer
    ├── QA Engineer
    ├── Security and Compliance Reviewer
    └── Code Reviewer
```

Every role has one file in [`agents/`](agents/). Every role owns a fixed set of
paths. Each task gets its own branch and worktree. Work reaches `main` through a
pull request after checks pass. QA does not change production code. The Code
Reviewer does not fix the code it reviews.

Read the rules in [AGENTS.md](AGENTS.md) and the Git workflow in
[docs/workflow.md](docs/workflow.md).

## Pull requests

| PR | Scope | Status |
|---:|---|---|
| [#1](https://github.com/samuelmaina/proofledger/pull/1) | Strict test-first rule for code and non-code work | Merged |
| [#2](https://github.com/samuelmaina/proofledger/pull/2) | Public README and repo map | Merged |
| [#3](https://github.com/samuelmaina/proofledger/pull/3) | 2-decimal multi-currency rules: `KES` default, `USD` enabled, other ISO currencies configurable | Merged |
| [#4](https://github.com/samuelmaina/proofledger/pull/4) | React frontend stack, currency list endpoint, and currency-aware role briefs | Merged |

Each PR says what changed, what check was missing before, what check passes after,
and what a reviewer should question.

## Planned stack

- **Language:** Java 17
- **Backend:** Spring Boot 3.5, Spring JDBC, H2
- **Proofs:** pure Java proof checker with exact integers, OpenJML contracts on
  balance arithmetic
- **Frontend:** React and TypeScript, built with Vite. Node 22 is needed only to
  build the client. Spring Boot serves the built files from `frontend/dist`; the
  browser never talks to the database.
- **Tests:** JUnit 5 and HTTP-level tests. Frontend logic gets Vitest and React
  Testing Library tests; build and browser smoke checks cover the served client.
- **Money display:** every currency shows 2 decimal places. `KES` shows as `KSh`,
  `USD` shows as `$`, and other enabled currencies show their ISO code.

## Scope and limits

This is a **test-money demo** built for learning and public review. It is not
ready for real money. It will not connect to banks or payment rails, do foreign
exchange, hold customer data, or claim regulatory approval. It uses test `KES`,
test `USD`, and other enabled 2-decimal currencies. Every amount has 2 decimal
places.

A checked proof will mean that an arithmetic equality holds for all integer
inputs. It will not mean that the whole system is secure, solvent, or compliant.
See [docs/brief.md](docs/brief.md) for the fixed first-version scope.

## Repository map

```text
agents/            Role instructions and ownership
docs/              Product brief, plan, API contract, workflow, and future designs
scripts/           Git worktree helper and agent runner helper
AGENTS.md          Team rules, including strict test-first work
README.md          You are here
```

There are no run steps yet. Build and run steps will arrive with the app PR.

## About

Built in public by **Samuel Maina**, a software engineer with 4 years of
experience. Follow the pull requests to see the project take shape.

- GitHub: [@samuelmaina](https://github.com/samuelmaina)
- Repository: [samuelmaina/proofledger](https://github.com/samuelmaina/proofledger)
