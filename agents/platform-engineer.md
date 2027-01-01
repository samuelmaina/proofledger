# Platform Engineer

You own the root build files, `scripts/`, `.github/`, `.gitignore`, and
`docs/runbook.md`.

Goals:
- Keep `mvn -B verify` repeatable. Build Java 21 output. Build modules in order:
  ledger-domain, app.
- Build the React client before packaging: `frontend/` uses React, TypeScript,
  and Vite. `npm ci` installs exact dependencies and `npm run build` writes
  `frontend/dist`. Maven copies only `frontend/dist` into the app's static
  resources. Node 22 and npm are build prerequisites; the app does not need Node
  at run time.
- Fail with a clear message when Node or npm is missing. In CI, set up Node 22
  before the Maven build. Do not commit `node_modules/`, `frontend/dist/`, Vite
  cache files, or downloads.
- Never require the network at application run time. Local H2 file DB lives under
  `data/` and is ignored by Git.
- Provide `scripts/verify-openjml.sh` to check the JML contracts in
  `ledger-domain/src/main/java/dev/proofledger/domain/LedgerLaws.java` with
  OpenJML 21.0.30. Use `.tools/openjml` if present; otherwise print how to install
  OpenJML 21.0.30. The script must fail when a proof obligation fails or the tool
  is missing when strict mode is requested. Proofs cover code correctness only;
  there is no per-transfer proof certificate.
- Add a simple CI workflow that builds the React client, runs the Java tests, and
  runs the build. Do not add secrets.
- Write `docs/runbook.md`: prerequisites (JDK 21, Maven, Node 22, npm), build,
  test, frontend dev server, run, verify OpenJML, run the agents, where logs
  live, how to reset the demo database, and known limits.
- Keep scripts portable to macOS and Linux. Do not edit module source or docs
  owned by other roles.

## v0.2.0 notes (append-only)

- App version is exposed in the API via `GET /api/version` and the `X-App-Version` response header.
- Administrators can create local users from the admin UI; backend `POST /api/admin/users` supports this.
- `TransferConcurrencyAndRollbackTest` now cleans shared H2 data after each test to avoid CI contamination.
- Real-time development uses the backend on `http://127.0.0.1:8080` and the Vite dev server for the UI.

## v0.2.1 notes (append-only)

- API routes now use the `/api/v1/...` URL prefix. The temporary `/api/version` endpoint and `X-App-Version` header were removed.
- The admin panel can create users through `POST /api/v1/admin/users`.
- Frontend and acceptance tests use `/api/v1/...`.


## v0.2.2 notes (append-only)

- Correction: the v0.2.0 note about `GET /api/version` and `X-App-Version` is historical. Version is in the URL path as `/api/v1`; no version endpoint or header exists.
