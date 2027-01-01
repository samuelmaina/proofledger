# Runbook (first version)

Owner: Platform Engineer.

## Prerequisites

- JDK 21
- Maven 3.9 or newer
- Node 22 and npm (build prerequisite only; the app does not need Node at run time)
- PostgreSQL 14 or newer, running locally, to run the app (Java tests use in-memory H2)
- OpenJML 21.0.30 only for the code-correctness check (for example in `.tools/openjml`
  or via `OPENJML_HOME`)

## Build

```bash
mvn -B verify
```

This is the repeatable build. It compiles and tests `ledger-domain`, then during the
root `prepare-package` phase it runs `scripts/build-frontend.sh` (which runs
`npm ci` and `npm run build` in `frontend/`), copies only `frontend/dist` into
`app/target/classes/static`, and packages `app` with the static client. The build
fails with a clear message when Node 22 or npm is missing.

To run only the frontend build or the Java tests:

```bash
scripts/build-frontend.sh   # npm ci + vite build, writes frontend/dist
mvn -B -pl ledger-domain test
mvn -B -pl app test
```

## Tests

```bash
mvn -B test        # Java tests
cd frontend && npm test
```

## Frontend development server

```bash
cd frontend
npm ci
npm run dev
```

The Vite dev server on port 5173 proxies `/api/v1` to the Spring Boot API on
`http://127.0.0.1:8080`. There is no server-side rendering and no CDN.

## Run the app

Create the local database once (as the local PostgreSQL superuser):

```bash
psql -d postgres -tAc "select 1 from pg_roles where rolname='proofledger'" | grep -q 1 \
  || psql -d postgres -c "create role proofledger login"
psql -d postgres -tAc "select 1 from pg_database where datname='proofledger'" | grep -q 1 \
  || createdb -O proofledger proofledger
psql -d proofledger -c "alter schema public owner to proofledger"
```

Then build and start the app:

```bash
mvn -B verify
java -jar app/target/app-0.2.0-SNAPSHOT.jar
```

The app creates its tables from `schema.sql` on startup. It binds to localhost and
connects to `jdbc:postgresql://127.0.0.1:5432/proofledger` as `proofledger` with no
password by default. To use another database, set `PROOFLEDGER_DB_URL`,
`PROOFLEDGER_DB_USER`, and `PROOFLEDGER_DB_PASSWORD`.

Local authentication is enabled. Bootstrap accounts are `admin` / `proofledger-admin`
(ADMIN) and `demo` / `proofledger-demo` (USER). Override them with
`PROOFLEDGER_ADMIN_PASSWORD` and `PROOFLEDGER_DEMO_PASSWORD`. The JWT signing
secret is `proofledger-local-demo-jwt-secret-change-me-now` by default; set
`PROOFLEDGER_JWT_SECRET` to at least 32 bytes before any shared use.

Open `http://127.0.0.1:8080/` for the ledger client, or
`http://127.0.0.1:8080/admin` for the admin panel. API calls require
`Authorization: Bearer <jwt>` except `POST /api/v1/v1/auth/login`.

Check that the packaged app serves the admin route:

```bash
curl -s http://127.0.0.1:8080/admin | grep -q "<title>ProofLedger</title>" && echo ADMIN_OK
```

Expected result: `ADMIN_OK`. The admin panel can create users through `POST /api/v1/admin/users`. Ledger data
stays append-only; admin routes require an ADMIN JWT.

## Run Java tests against PostgreSQL

The default `mvn -B test` profile uses in-memory H2. To run the same app tests against
a local PostgreSQL test database:

```bash
psql -d postgres -tAc "select 1 from pg_database where datname='proofledger_test'" | grep -q 1 \
  || createdb -O proofledger proofledger_test
psql -d proofledger_test -c "alter schema public owner to proofledger"
mvn -B test \
  -Dspring.datasource.url=jdbc:postgresql://127.0.0.1:5432/proofledger_test \
  -Dspring.datasource.driver-class-name=org.postgresql.Driver \
  -Dspring.datasource.username=proofledger -Dspring.datasource.password=
```

## Verify OpenJML code-correctness proofs

```bash
scripts/verify-openjml.sh
scripts/verify-openjml.sh --strict
```

The script checks `LedgerLaws.java` only. It uses `$OPENJML_HOME` when set, else
`.tools/openjml/openjml`. It fails in strict mode when a proof obligation fails or
when OpenJML is missing. OpenJML checks code correctness only; it does not prove SQL,
HTTP, concurrency, idempotency, currency configuration, or the React client.

To install OpenJML 21.0.30 locally, download the release zip for your platform from
the OpenJML GitHub releases page, unpack it into `.tools/openjml` so that
`.tools/openjml/openjml` exists, and run `./mac-setup` once on macOS.

## Run the agents

Each role works in its own worktree and branch from `main`:

```bash
scripts/agent-worktree.sh start proof-engineer openjml-fix
python3 scripts/run-agent-pty.py proof-engineer .worktrees/proof-engineer-openjml-fix "$(cat prompt.txt)" 1500
scripts/agent-worktree.sh clean proof-engineer openjml-fix
```

- The agent prompt must tell the agent to write `.agent-done` in its worktree.
- `scripts/run-agent-pty.py` waits for `.agent-done`, ends the session, and writes
  plain-text and raw logs under `.agent-runs/<name>.log` and `.agent-runs/<name>.raw.log`.
- `.agent-runs/`, `.worktrees/`, `.tools/`, and `.agent-done` are ignored by Git.
- The Freebuff CLI allows one active session at a time on the free plan; run one agent
  at a time, or use the same session role by role.

## Reset the demo database

Stop the app, then clear the schema and start again:

```bash
psql -d proofledger -c "drop schema public cascade; create schema public authorization proofledger;"
```

## Known limits

- Test money only. No real-money, bank, or payment use.
- All enabled currencies use exactly 2 decimal places.
- No foreign exchange or cross-currency transfers.
- JML/OpenJML proves the contracts written on `LedgerLaws`, not the whole system.
- Append-only ledger entries are enforced by code paths, tests, and integrity checks.
  The local PostgreSQL demo role owns the database and has full rights; production
  needs a restricted database role with only INSERT/SELECT on ledger tables.
- The browser was not tested in a real browser here; client tests run in jsdom.
- The `/admin` panel requires an ADMIN JWT and exposes ledger data on localhost only.
  It can create users; it adds no update or delete paths for ledger data.
