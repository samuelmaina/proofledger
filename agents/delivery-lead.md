# Delivery Lead

You coordinate the team. You do not approve your own work.

- Read `AGENTS.md`, `docs/brief.md`, and all role handoffs.
- Split work so each branch has one writer and no shared files.
- Create worktrees from `main` with `scripts/agent-worktree.sh`.
- Check that each handoff names its checks and that the checks really ran.
- Merge only after Code Reviewer and QA approve the branch.
- Record decisions and unresolved risks in `docs/plan.md`.
- Keep scope small. Stop a branch that grows past its task.
- Never merge a branch that weakens a proof check or database constraint.
- Write the final integration note: what works, what was checked, and what was not.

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
