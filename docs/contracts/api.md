# HTTP API contract (first version)

All money fields are integer minor units (cents for the test USD label). All
error responses use Spring `ProblemDetail` JSON with at least `status`, `title`,
and `detail`. Base path: `/api`.

## Accounts

`POST /api/accounts`

```json
{ "name": "Ada Wallet", "openingBalanceMinor": 10000 }
```

Rules: `name` is 1 to 80 characters after trim; `openingBalanceMinor` is 0 to
1,000,000,000,000. Returns `201` with an account:

```json
{ "id": 1, "name": "Ada Wallet", "openingBalanceMinor": 10000,
  "balanceMinor": 10000, "version": 0, "createdAt": "2026-12-30T08:00:00Z" }
```

`GET /api/accounts` returns an array ordered by `id`.

## Transfers

`POST /api/transfers` with header `Idempotency-Key` (1 to 80 visible characters)
and body:

```json
{ "sourceAccountId": 1, "destinationAccountId": 2, "amountMinor": 2500 }
```

Rules: source and destination exist, are different, and amount is 1 to
1,000,000,000,000. The source must have enough balance. The destination balance
after the transfer must stay at or below 1,000,000,000,000.

Returns `201` for a new transfer, `200` for an idempotent replay. Body:

```json
{
  "id": 1, "sourceAccountId": 1, "destinationAccountId": 2,
  "amountMinor": 2500, "createdAt": "2026-12-30T08:00:00Z",
  "replayed": false,
  "postings": [
    { "accountId": 2, "direction": "DEBIT", "amountMinor": 2500 },
    { "accountId": 1, "direction": "CREDIT", "amountMinor": 2500 }
  ]
}
```

`GET /api/transfers` returns transfers newest first, without `postings` or
`replayed`. `GET /api/transfers/{id}` returns one transfer in the same shape as
the create response. Unknown id returns `404`.

Error statuses: `400` invalid input, `404` missing account, `409` idempotency
conflict, `422` insufficient funds or balance limit, `500` unexpected failure.

## Proofs

Expressions are trees. `op` is one of `const` (has `value`, a decimal string),
`var` (has `name`), `add` (has `left`, `right`), or `neg` (has `operand`).
Unused fields are omitted.

```json
{
  "title": "A transfer keeps the combined balance unchanged",
  "explanation": "total_after = ((total_before + amount) + -amount) = total_before",
  "claim": { "left": { "op": "add", "left": {"op":"add", "left":{"op":"var","name":"total_before"}, "right":{"op":"var","name":"amount"}}, "right": {"op":"neg","operand":{"op":"var","name":"amount"}} }, "right": {"op":"var","name":"total_before"} },
  "steps": [
    { "rule": "ARITHMETIC", "equation": { "left": {}, "right": {} } }
  ]
}
```

Rules: `ARITHMETIC` accepts an equation whose two sides have the same normal
form over integer linear expressions. `REFLEXIVITY` accepts identical sides.
Steps must chain: the first step starts at `claim.left`, each later step starts
at the previous step's right side, and the last step ends at `claim.right`.

`GET /api/transfers/{id}/proof` returns the stored certificate. Unknown transfer
or proof returns `404`.

`POST /api/proofs/verify` accepts a certificate and returns `200`:

```json
{ "valid": true, "checkedSteps": 3, "message": "Proof is valid." }
```

A malformed certificate returns `valid: false`; malformed JSON returns `400`.

## Integrity

`GET /api/integrity` returns:

```json
{
  "ok": true, "totalOpeningBalanceMinor": 20000, "totalBalanceMinor": 20000,
  "accountsChecked": 2, "transfersChecked": 1, "certificatesChecked": 1,
  "problems": []
}
```
