# ProofLedger

### A fintech ledger that proves its own math.

[![Status](https://img.shields.io/badge/status-early%20design-f59e0b)](docs/plan.md)

ProofLedger is a small multi-currency fintech ledger. Its first goal is
correctness, with safe retries and idempotent transfers at the center. Every
transfer will carry a machine-checkable proof that the combined balance of its
two accounts, in one currency, does not change.

**Status: early build.** The product brief, API contract, team roles, and
test-first rules are in place. Code is being built test-first, starting with the
proof kernel.

## The idea

A transfer adds money to one account and removes the same amount from another
account in the same currency.

```text
total_after = ((total_before + amount) + -amount)
            = (total_before + (amount + -amount))
            = (total_before + 0)
            = total_before
```

Each transfer will get a proof certificate with that claim and its steps, in
minor units of one currency. Both accounts must share that currency, so the
proof needs no exchange rate. Cross-currency transfers are rejected. A small
pure Java checker verifies every step.

The checker proves arithmetic equalities only. Overdraft checks, access control,
and database rules have their own guards and tests.

## Planned stack

- **Language:** Java 21
- **Backend:** REST API with Spring Boot 3.5, JDBC, and H2
- **Proofs:** pure Java checker with exact whole numbers; OpenJML contracts on
  core balance arithmetic
- **Frontend:** React and TypeScript, built with Vite; Spring Boot serves the
  built files as static content
- **Tests:** JUnit 5, HTTP tests, Vitest, and React Testing Library
- **Money:** integer minor units only, exactly 2 decimal places for every
  currency. `KES` is default (shown as `KSh`); `USD` (`$`) is also enabled.
  Other 2-decimal ISO 4217 currencies can be enabled. No floating point.

## Correctness first

Correctness is the main goal of the code. Every rule has a test. No test or proof
check is weakened to make another check pass. Idempotency is a core correctness
rule, not an extra:

- Every transfer requires an `Idempotency-Key`.
- The same key with the same request returns the original transfer and never
  posts twice.
- The same key with a different request is rejected, so a key cannot be reused
  for another transfer.
- A retry after a timeout or crash cannot double-post. The key check, both
  account locks, balance changes, postings, transfer row, and proof row all work
  inside one transaction.

## Planned rules

- Each account has one currency. Totals in different currencies are never added.
- For each currency, total balances equal total opening balances.
- Transfers happen only between accounts with the same currency. No FX.
- Each transfer has one debit and one credit for the same amount. A transfer
  never makes an account balance negative.
- A transfer stores its balance changes, postings, and proof together, or not at
  all.

The API shapes are in [docs/contracts/api.md](docs/contracts/api.md).

## How the team works

The Delivery Lead coordinates specialist roles for requirements, design, proof,
backend, frontend, platform, QA, security, and code review. Each role owns fixed
paths in [agents/](agents/). Work is test-first, uses small branches, and reaches
`main` after review. Rules are in [AGENTS.md](AGENTS.md); workflow is in
[docs/workflow.md](docs/workflow.md).

## Scope and limits

This is a **test-money demo** for learning and review. It is not ready
for real money. It will not connect to banks or payment rails, do foreign
exchange, hold customer data, or claim regulatory approval. A checked proof
shows that an arithmetic equality holds for all integer inputs. It does not make
the whole system secure, solvent, or compliant. See
[docs/brief.md](docs/brief.md) for the full scope.

## About

Built by **Samuel Maina**, a software engineer with 4 years of experience.

- GitHub: [@samuelmaina](https://github.com/samuelmaina)
- Repository: [samuelmaina/proofledger](https://github.com/samuelmaina/proofledger)
