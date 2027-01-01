# HTTP API contract (first version)

All money fields are integer minor units. Every enabled currency uses exactly 2
decimal places: 100 minor units equal 1 major unit. Example: `2500` means `USD
25.00` or `KES 25.00`. Never send a decimal amount to the API.

Currencies are uppercase ISO 4217 three-letter codes. `KES` is the default
currency. `USD` is also enabled by default. Other valid ISO 4217 codes that use 2
decimal places can be enabled through configuration. A missing currency on
account creation means `KES`. An unknown or disabled currency is rejected with
`400`.

All error responses use Spring `ProblemDetail` JSON with at least `status`, `title`,
and `detail`. Base path: `/api/v1`. Transfers and ledger entries are append-only:
the API has no update or delete endpoints. A transfer is verified from its
stored append-only entries and per-currency reconciliation. There is no
per-transfer proof certificate.

## Authentication and authorization

`POST /api/v1/v1/auth/login` is the only public `/api/v1` endpoint. Every other `/api/v1`
endpoint requires `Authorization: Bearer <token>`. Tokens are standard HS256 JSON Web Tokens (JWT) with claims `iss` (`proofledger`),
`sub` (username), `uid`, `role`, `jti`, `iat`, and `exp`. Missing, malformed,
expired, revoked, or unknown tokens return `401` ProblemDetail with
`WWW-Authenticate: Bearer`. Logout revokes the JWT `jti`. A signed-in user without the needed role gets `403`
ProblemDetail.

Roles are `ADMIN` and `USER`. Both roles can use currencies, accounts, transfers,
and integrity. Only `ADMIN` can call `/api/v1/v1/admin/**`. `/admin` in the client is
shown only to `ADMIN`; the server still enforces every API role rule.

`POST /api/v1/v1/auth/login`

```json
{ "username": "admin", "password": "proofledger-admin" }
```

Returns `200`:

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9.payload.signature",
  "tokenType": "Bearer",
  "expiresAt": "2027-01-01T22:00:00Z",
  "user": {
    "id": 1, "username": "admin", "role": "ADMIN",
    "enabled": true, "createdAt": "2027-01-01T08:00:00Z"
  }
}
```

Wrong username or password returns `401` with detail `invalid username or password`.
A missing or invalid field returns `400`.

`GET /api/v1/v1/auth/me` returns the same `user` shape for the bearer token.

`POST /api/v1/v1/auth/logout` revokes the current bearer token and returns `204`.

`GET /api/v1/v1/admin/users` (ADMIN only) returns users ordered by `id`, each with `id`,
`username`, `role`, `enabled`, and `createdAt`. Password hashes and tokens are
never returned.

`POST /api/v1/v1/admin/users` (ADMIN only) with body:

```json
{ "username": "alice", "password": "correct-horse-1", "role": "USER" }
```

`username` is 3 to 40 characters, lowercase letters, digits, `.`, `_`, or `-`.
`password` is 12 to 128 characters. `role` is `ADMIN` or `USER`. Returns `201`
with the user shape without password data. Duplicate username returns `409`.
Invalid input returns `400`.

## Currencies

`GET /api/v1/v1/currencies` returns the enabled currencies for the UI selectors:

```json
{
  "defaultCurrency": "KES",
  "currencies": [
    { "code": "KES", "decimals": 2 },
    { "code": "USD", "decimals": 2 }
  ]
}
```

`currencies` is sorted by code and includes the default currency. `KES` and `USD`
are enabled by default. Other enabled 2-decimal ISO 4217 codes appear in the same
shape. `decimals` is always `2` in the first version.

## Accounts

`POST /api/v1/v1/accounts`

```json
{ "name": "Ada Wallet", "currency": "KES", "openingBalanceMinor": 10000 }
```

Rules: `name` is 1 to 80 characters after trim; `currency`, when present, is an
enabled 3-letter code; `openingBalanceMinor` is 0 to 1,000,000,000,000 minor
units. `currency` is optional and defaults to `KES`. Returns `201` with an
account:

```json
{
  "id": 1, "name": "Ada Wallet", "currency": "KES",
  "openingBalanceMinor": 10000, "balanceMinor": 10000,
  "version": 0, "createdAt": "2026-12-30T08:00:00Z"
}
```

`GET /api/v1/v1/accounts` returns an array ordered by `id`. An optional query parameter
`currency=USD` returns only accounts in that enabled currency; an unknown or
disabled value returns `400`.

## Transfers

`POST /api/v1/v1/transfers` with header `Idempotency-Key` (1 to 80 visible characters)
and body:

```json
{ "sourceAccountId": 1, "destinationAccountId": 2, "amountMinor": 2500 }
```

Rules: source and destination exist, are different, use the same enabled
currency, and amount is 1 to 1,000,000,000,000 minor units. A transfer does not
take a currency field: its currency is the shared currency of its two accounts. A
cross-currency transfer is rejected with `400`. The source must have enough
balance. The destination balance after the transfer must stay at or below
1,000,000,000,000 minor units.

Returns `201` for a new transfer, `200` for an idempotent replay. Body:

```json
{
  "id": 1, "sourceAccountId": 1, "destinationAccountId": 2,
  "currency": "KES", "amountMinor": 2500,
  "createdAt": "2026-12-30T08:00:00Z", "replayed": false,
  "postings": [
    { "accountId": 2, "direction": "DEBIT", "amountMinor": 2500 },
    { "accountId": 1, "direction": "CREDIT", "amountMinor": 2500 }
  ]
}
```

An idempotent replay must match the stored source account, destination account,
and amount. The currency follows from those accounts. A new transfer appends one
`DEBIT` entry to the destination and one `CREDIT` entry to the source in the
shared currency. There is no update or delete path for transfers or entries.
`GET /api/v1/v1/transfers` returns transfers newest first, without `postings` or
`replayed`, and includes `currency`. `GET /api/v1/v1/transfers/{id}` returns one
transfer in the same shape as the create response. Unknown id returns `404`.

Error statuses: `400` invalid input, unknown or disabled currency, or
cross-currency transfer; `401` missing or invalid authentication (or bad login);
`403` authenticated user lacks the role; `404` missing account; `409`
idempotency conflict or duplicate username; `422` insufficient funds or balance
limit; `500` unexpected failure. There are no
per-transfer proof endpoints; code correctness is checked with JML contracts and
OpenJML, and transactions are verified from the append-only ledger.

## Integrity

`GET /api/v1/v1/integrity` reconciles each currency separately and returns:

```json
{
  "ok": true,
  "totals": [
    { "currency": "KES", "totalOpeningBalanceMinor": 150000, "totalBalanceMinor": 150000 },
    { "currency": "USD", "totalOpeningBalanceMinor": 20000, "totalBalanceMinor": 20000 }
  ],
  "accountsChecked": 3, "transfersChecked": 1,
  "problems": []
}
```

`totals` has one entry per currency that has at least one account, sorted by
currency code. `ok` is true only when every currency total, account balance, and
journal rule passes its check against the append-only entries. Totals in
different currencies are never added together.
