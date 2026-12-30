# Code-correctness proofs (LedgerLaws)

This project does not generate a proof for each transaction. Proofs apply to the
core balance code only.

## What is proved

`ledger-domain/src/main/java/dev/proofledger/domain/LedgerLaws.java` holds the
arithmetic rules for one same-currency transfer in integer minor units. OpenJML
checks the JML contracts on this class.

- `debit(balance, amount)`:
  - requires balance and amount in valid bounds and `balance + amount <= MAX_BALANCE`
  - ensures result is `balance + amount`
- `credit(balance, amount)`:
  - requires balance and amount in valid bounds and `amount <= balance`
  - ensures result is `balance - amount` and result is not negative
- `conservation(source, destination, amount)`:
  - requires valid balances and a valid amount
  - ensures `sourceAfter + destinationAfter == source + destination`

Money uses integer minor units. Every enabled currency has exactly 2 decimal
places: `2.25` major units is `225` minor units. The contracts use `long` minor
units. No floating-point math is used.

## Test-first evidence

First failing check: `LedgerLawsTest` failed to compile before `LedgerLaws`
existed (`cannot find symbol LedgerLaws`, exit 1) with:

```bash
JAVA_HOME=/Users/sam/Library/Java/JavaVirtualMachines/corretto-21.0.3/Contents/Home mvn -B -pl ledger-domain test
```

Passing check: after adding `LedgerLaws.java`, the same command passed with
`Tests run: 5, Failures: 0, Errors: 0, Skipped: 0` (exit 0).

## OpenJML

Script:

```bash
scripts/verify-openjml.sh
scripts/verify-openjml.sh --strict
```

Result on 2026-12-30: OpenJML 21.0.30 was not installed on this machine. The
non-strict script exited 0 and printed that it skipped the proof check. The
strict script must fail when OpenJML is missing.

## Limits

OpenJML checks only the contracts written on `LedgerLaws`. It does not prove:
- SQL schema or database constraints
- transaction atomicity, row locking, or concurrency
- idempotency or duplicate-key handling
- HTTP request handling or JSON validation
- currency configuration, the append-only repository, or the React client

Transactions are verified from append-only ledger entries and per-currency
integrity checks, not by a per-transfer proof certificate.
