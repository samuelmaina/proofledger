# Runbook (first version)

Owner: Platform Engineer. Status: early build.

## Prerequisites

- JDK 21
- Maven 3.9 or newer
- Node 22 and npm
- OpenJML 21.0.30 only for the code-correctness check

## Build

```bash
# Optional frontend build
cd frontend
npm ci
npm run build
cd ..

# Backend and ledger domain
mvn -B verify
```

Maven builds `ledger-domain` first, then `app`. The app packages the React build
from `frontend/dist` as static resources when that directory exists. It does not
need Node at run time.

## Tests

```bash
mvn -B test
```

## Frontend development server

```bash
cd frontend
npm ci
npm run dev
```

The dev server talks to the Spring Boot API on localhost. There is no server-side
rendering and no CDN.

## Run the app

```bash
mvn -B -pl app -am spring-boot:run
```

Default config binds to localhost. Local H2 data lives under `data/` and is
ignored by Git.

## Verify OpenJML code-correctness proofs

```bash
scripts/verify-openjml.sh
scripts/verify-openjml.sh --strict
```

The script checks `LedgerLaws.java` only. It fails in strict mode when a proof
obligation fails or OpenJML is missing. OpenJML checks code correctness only; it
does not prove SQL, HTTP, concurrency, idempotency, currency configuration, or
the React client.

## Reset the demo database

Stop the app, then delete the H2 files under `data/` and start again.

## Known limits

- Test money only. No real-money, bank, or payment use.
- All enabled currencies use exactly 2 decimal places.
- No foreign exchange or cross-currency transfers.
- JML/OpenJML proves the contracts written on `LedgerLaws`, not the whole
  system.
- Append-only ledger entries are enforced by code paths, tests, and integrity
  checks. The local H2 demo does not add separate database permissions.
