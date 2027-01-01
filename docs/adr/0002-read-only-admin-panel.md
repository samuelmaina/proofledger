# ADR 0002: Read-only admin panel using existing read endpoints

Status: accepted. Date: 2027-01-01.

## Context

The product owner asked for an admin panel built with the multi-agent workflow.
The first version is a local test-money ledger. It already exposes accounts,
transfers, currencies, and per-currency integrity over read APIs, and the React
client shows a user dashboard. Append-only ledger rows and account balances must
not gain update or delete paths. User accounts, login, and roles are out of scope
for the first version.

## Decision

Add a read-only admin panel at `/admin` in the existing React client.

1. Spring Boot forwards `/admin` and `/admin/` to `/index.html` so direct links
   work when the app is packaged. The React entry point selects the admin view
   from the pathname.
2. The panel uses only existing read endpoints: currencies, accounts, transfer
   summaries and details, and integrity. The API contract does not change.
3. The panel shows integrity status and problems, per-currency totals (never
   combined), enabled currencies, full account records, and full transfer entries.
4. The panel has no create, update, delete, or proof controls. Ledger and transfer
   append-only rules stay unchanged.
5. The panel has no authentication in this version. It is a local operator view
   bound to `127.0.0.1`, with the "Test money only" label and a read-only notice.
   Authentication and authorization are required before a shared-host or public
   deployment.

## Alternatives

- **New admin API endpoint:** rejected for this version. Existing read endpoints
  already provide the data, so a new endpoint would add contract and security
  surface without a new rule.
- **Admin actions to reset or delete data:** rejected. Delete or reset paths
  would conflict with append-only ledger rules. Local demo reset stays a runbook
  database command.
- **Separate admin application:** rejected. It adds a second build and deploy
  unit with no benefit for a local demo.
- **No SPA forward for `/admin`:** rejected. A browser reload or direct link
  would return 404 in the packaged app.

## Consequences

Positive:
- Operators get one place to inspect the full ledger and integrity state.
- No write surface, contract change, or ledger rule change is added.
- Existing tests and the typed API client stay reusable.

Negative and risks:
- Without login, anyone who can reach localhost can view all test-money ledger
  data. The app binds to localhost and displays a local read-only notice.
- The panel loads all transfer details for inspection. This is acceptable at
  local demo scale; add paging or limits before larger or public use.
- Spring Boot must keep the `/admin` forward aligned with the React route. A
  backend test and a black-box acceptance test cover it.
