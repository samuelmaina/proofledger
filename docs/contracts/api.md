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
and `detail`. Base path: `/api`.

## Currencies

`GET /api/currencies` returns the enabled currencies for the UI selectors:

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

`POST /api/accounts`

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

`GET /api/accounts` returns an array ordered by `id`. An optional query parameter
`currency=USD` returns only accounts in that enabled currency; an unknown or
disabled value returns `400`.

## Transfers

`POST /api/transfers` with header `Idempotency-Key` (1 to 80 visible characters)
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
and amount. The currency follows from those accounts. `GET /api/transfers`
returns transfers newest first, without `postings` or `replayed`, and includes
`currency`. `GET /api/transfers/{id}` returns one transfer in the same shape as
the create response. Unknown id returns `404`.

Error statuses: `400` invalid input, unknown or disabled currency, or
cross-currency transfer; `404` missing account; `409` idempotency conflict; `422`
insufficient funds or balance limit; `500` unexpected failure.

## Proofs

Expressions are trees. `op` is one of `const` (has `value`, a decimal string),
`var` (has `name`), `add` (has `left`, `right`), or `neg` (has `operand`).
Unused fields are omitted.

```json
{
  "title": "A transfer keeps the combined balance unchanged",
  "explanation": "total_after = ((total_before + amount) + -amount) = total_before",
  "claim": {
    "left": {
      "op": "add",
      "left": { "op": "add", "left": { "op": "var", "name": "total_before" }, "right": { "op": "var", "name": "amount" } },
      "right": { "op": "neg", "operand": { "op": "var", "name": "amount" } }
    },
    "right": { "op": "var", "name": "total_before" }
  },
  "steps": [
    { "rule": "ARITHMETIC", "equation": { "left": {}, "right": {} } }
  ]
}
```

Rules: `ARITHMETIC` accepts an equation whose two sides have the same normal
form over integer linear expressions. `REFLEXIVITY` accepts identical sides.
Steps must chain: the first step starts at `claim.left`, each later step starts
at the previous step's right side, and the last step ends at `claim.right`.

Certificates have no currency field. They prove the minor-unit arithmetic of one
transfer in the shared currency of its two accounts. They do not prove an exchange
rate or a cross-currency conversion.

`GET /api/transfers/{id}/proof` returns the stored certificate. Unknown transfer
or proof returns `404`.

`POST /api/proofs/verify` accepts a certificate and returns `200`:

```json
{ "valid": true, "checkedSteps": 3, "message": "Proof is valid." }
```

A malformed certificate returns `valid: false`; malformed JSON returns `400`.

## Integrity

`GET /api/integrity` reconciles each currency separately and returns:

```json
{
  "ok": true,
  "totals": [
    { "currency": "KES", "totalOpeningBalanceMinor": 150000, "totalBalanceMinor": 150000 },
    { "currency": "USD", "totalOpeningBalanceMinor": 20000, "totalBalanceMinor": 20000 }
  ],
  "accountsChecked": 3, "transfersChecked": 1, "certificatesChecked": 1,
  "problems": []
}
```

`totals` has one entry per currency that has at least one account, sorted by
currency code. `ok` is true only when every currency total, account balance,
transfer, and stored proof passes its check. Totals in different currencies are
never added together.
