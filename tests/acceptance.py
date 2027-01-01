#!/usr/bin/env python3
"""Black-box acceptance tests for ProofLedger over HTTP.

Usage:
  python3 tests/acceptance.py http://127.0.0.1:18081
  python3 tests/acceptance.py --extra-currency http://127.0.0.1:18082

The app must be running and bound to the given base URL. Uses only Python's
standard library.
"""
from __future__ import annotations

import json
import sys
import threading
import urllib.error
import urllib.request
import uuid

MAX = 1_000_000_000_000


def call(base, method, path, body=None, headers=None, raw=None):
    url = base + path
    hdrs = {"Content-Type": "application/json"}
    if headers:
        hdrs.update(headers)
    data = None
    if raw is not None:
        data = raw.encode("utf-8")
    elif body is not None:
        data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(url, data=data, method=method, headers=hdrs)
    try:
        with urllib.request.urlopen(req, timeout=15) as response:
            text = response.read().decode("utf-8", "replace")
            try:
                parsed = json.loads(text) if text else None
            except json.JSONDecodeError:
                parsed = None
            return response.status, parsed, text
    except urllib.error.HTTPError as err:
        text = err.read().decode("utf-8", "replace")
        try:
            parsed = json.loads(text) if text else None
        except json.JSONDecodeError:
            parsed = None
        return err.code, parsed, text


def key():
    return "qa-" + str(uuid.uuid4())


class Suite:
    def __init__(self, base):
        self.base = base
        self.token = None
        self.user = None
        self.passed = 0
        self.failed = []

    def run(self, test_id, name, fn):
        try:
            fn()
            self.passed += 1
            print(f"PASS {test_id} {name}")
        except Exception as err:  # noqa: BLE001 - report every failed test
            self.failed.append((test_id, name, str(err)))
            print(f"FAIL {test_id} {name}: {err}")

    def get(self, path, auth=True, **kw):
        headers = dict(kw.pop("headers", None) or {})
        if auth and self.token:
            headers.setdefault("Authorization", f"Bearer {self.token}")
        if headers:
            kw["headers"] = headers
        return call(self.base, "GET", path, **kw)

    def post(self, path, body=None, auth=True, **kw):
        headers = dict(kw.pop("headers", None) or {})
        if auth and self.token:
            headers.setdefault("Authorization", f"Bearer {self.token}")
        if headers:
            kw["headers"] = headers
        return call(self.base, "POST", path, body=body, **kw)

    def accounts(self):
        status, body, text = self.get("/api/v1/accounts")
        assert status == 200, f"GET /api/v1/accounts -> {status} {text}"
        return body

    def login(self, username="admin", password="proofledger-admin"):
        status, body, text = call(self.base, "POST", "/api/v1/auth/login",
                                 body={"username": username, "password": password})
        assert status == 200, f"POST /api/v1/auth/login -> {status} {text}"
        assert isinstance(body, dict) and body.get("token"), text
        assert body.get("tokenType") == "Bearer", text
        self.token = body["token"]
        self.user = body["user"]
        return body

    def auth_headers(self):
        return {"Authorization": f"Bearer {self.token}"} if self.token else {}

    def account(self, account_id):
        for item in self.accounts():
            if item["id"] == account_id:
                return item
        raise AssertionError(f"account {account_id} not found")

    def create_account(self, name, currency=None, opening=0, expect=201):
        payload = {"name": name, "openingBalanceMinor": opening}
        if currency is not None:
            payload["currency"] = currency
        status, body, text = self.post("/api/v1/accounts", payload)
        assert status == expect, f"create account expected {expect} got {status}: {text}"
        return body

    def transfer(self, source, destination, amount, idem=None, expect=201):
        headers = {} if idem is None else {"Idempotency-Key": idem}
        status, body, text = self.post(
            "/api/v1/transfers",
            {"sourceAccountId": source, "destinationAccountId": destination, "amountMinor": amount},
            headers=headers,
        )
        assert status == expect, f"transfer expected {expect} got {status}: {text}"
        return body

    def transfer_count(self):
        status, body, text = self.get("/api/v1/transfers")
        assert status == 200, f"GET /api/v1/transfers -> {status} {text}"
        return len(body)

    def balance(self, account_id):
        return self.account(account_id)["balanceMinor"]


def check_problem(status, body, expected_status):
    assert status == expected_status, f"expected {expected_status}, got {status}"
    assert isinstance(body, dict), f"expected ProblemDetail JSON, got {body!r}"
    for field in ("status", "title", "detail"):
        assert field in body and body[field], f"ProblemDetail missing {field}: {body}"
    assert body["status"] == expected_status, f"ProblemDetail status mismatch: {body}"


def test_fr01_currencies(s: Suite):
    status, body, text = s.get("/api/v1/currencies")
    assert status == 200, f"status {status} {text}"
    assert body["defaultCurrency"] == "KES", body
    codes = [item["code"] for item in body["currencies"]]
    assert codes == ["KES", "USD"], codes
    assert all(item["decimals"] == 2 for item in body["currencies"]), body


def test_fr02_accounts(s: Suite):
    default = s.create_account("Ada Default", opening=10000)
    assert default["currency"] == "KES", default
    assert default["balanceMinor"] == 10000 and default["openingBalanceMinor"] == 10000, default
    assert default["version"] == 0, default

    usd = s.create_account("Dollar Wallet", currency="USD", opening=2500)
    assert usd["currency"] == "USD" and usd["balanceMinor"] == 2500, usd

    zero = s.create_account("Zero", currency="KES", opening=0)
    assert zero["balanceMinor"] == 0, zero

    before = len(s.accounts())
    invalid = [
        {"name": "", "openingBalanceMinor": 100},
        {"name": "   ", "openingBalanceMinor": 100},
        {"name": "a" * 81, "openingBalanceMinor": 100},
        {"name": "Neg", "openingBalanceMinor": -1},
        {"name": "Big", "openingBalanceMinor": MAX + 1},
        {"name": "Frac", "openingBalanceMinor": 10.5},
        {"name": "Text", "openingBalanceMinor": "abc"},
        {"name": "Euro", "currency": "EUR", "openingBalanceMinor": 100},
        {"name": "Bad", "currency": "US", "openingBalanceMinor": 100},
    ]
    for payload in invalid:
        status, body, text = s.post("/api/v1/accounts", payload)
        check_problem(status, body, 400)
    assert len(s.accounts()) == before, "invalid account requests must not store rows"

    maxed = s.create_account("At Limit", currency="KES", opening=MAX)
    assert maxed["balanceMinor"] == MAX, maxed


def test_fr03_list_filter(s: Suite):
    kes = s.create_account("Filter KES", currency="KES", opening=100)
    usd = s.create_account("Filter USD", currency="USD", opening=200)
    status, items, text = s.get("/api/v1/accounts")
    assert status == 200, text
    ids = [item["id"] for item in items]
    assert ids == sorted(ids), "accounts must be ordered by id"
    status, usd_only, text = s.get("/api/v1/accounts?currency=USD")
    assert status == 200, text
    assert all(item["currency"] == "USD" for item in usd_only), usd_only
    assert any(item["id"] == usd["id"] for item in usd_only), usd_only
    assert all(item["id"] != kes["id"] for item in usd_only), usd_only
    status, kes_only, text = s.get("/api/v1/accounts?currency=KES")
    assert status == 200 and all(item["currency"] == "KES" for item in kes_only), text
    status, body, text = s.get("/api/v1/accounts?currency=EUR")
    check_problem(status, body, 400)


def test_fr04_transfer_shape_and_validation(s: Suite):
    source = s.create_account("T4 Source", currency="KES", opening=10000)["id"]
    dest = s.create_account("T4 Dest", currency="KES", opening=0)["id"]
    usd = s.create_account("T4 USD", currency="USD", opening=100)["id"]

    transfer = s.transfer(source, dest, 2500, key())
    assert transfer["currency"] == "KES", transfer
    assert transfer["amountMinor"] == 2500 and transfer["replayed"] is False, transfer
    postings = transfer["postings"]
    assert len(postings) == 2, postings
    assert any(p["direction"] == "DEBIT" and p["accountId"] == dest and p["amountMinor"] == 2500 for p in postings), postings
    assert any(p["direction"] == "CREDIT" and p["accountId"] == source and p["amountMinor"] == 2500 for p in postings), postings
    assert s.balance(source) == 7500 and s.balance(dest) == 2500

    transfers_before = s.transfer_count()
    s.transfer(source, source, 100, key(), expect=400)
    s.transfer(source, usd, 100, key(), expect=400)
    s.transfer(source, 987654, 100, key(), expect=404)
    for amount in (0, -1, MAX + 1):
        s.transfer(source, dest, amount, key(), expect=400)
    status, body, _ = s.post(
        "/api/v1/transfers",
        {"sourceAccountId": source, "destinationAccountId": dest, "amountMinor": 10.5},
        headers={"Idempotency-Key": key()},
    )
    check_problem(status, body, 400)
    status, body, _ = s.post(
        "/api/v1/transfers",
        {"sourceAccountId": source, "destinationAccountId": dest, "amountMinor": 100},
    )
    check_problem(status, body, 400)
    for bad_key in ("", "   ", "a" * 81):
        status, body, _ = s.post(
            "/api/v1/transfers",
            {"sourceAccountId": source, "destinationAccountId": dest, "amountMinor": 100},
            headers={"Idempotency-Key": bad_key},
        )
        check_problem(status, body, 400)
    assert s.transfer_count() == transfers_before, "invalid transfers must not add rows"
    assert s.balance(source) == 7500 and s.balance(dest) == 2500 and s.balance(usd) == 100


def test_fr05_limits(s: Suite):
    source = s.create_account("T5 Source", currency="KES", opening=1000)["id"]
    dest = s.create_account("T5 Dest", currency="KES", opening=0)["id"]
    before = s.transfer_count()
    s.transfer(source, dest, 2000, key(), expect=422)
    assert s.transfer_count() == before, "overdraft must not add rows"
    assert s.balance(source) == 1000 and s.balance(dest) == 0
    s.transfer(source, dest, 1000, key(), expect=201)
    assert s.balance(source) == 0 and s.balance(dest) == 1000

    rich = s.create_account("T5 Rich", currency="KES", opening=10000)["id"]
    nearly = s.create_account("T5 NearlyFull", currency="KES", opening=MAX - 500)["id"]
    s.transfer(rich, nearly, 501, key(), expect=422)
    assert s.balance(nearly) == MAX - 500
    s.transfer(rich, nearly, 500, key(), expect=201)
    assert s.balance(nearly) == MAX and s.balance(rich) == 9500


def test_fr06_idempotency(s: Suite):
    source = s.create_account("T6 Source", currency="KES", opening=10000)["id"]
    dest = s.create_account("T6 Dest", currency="KES", opening=0)["id"]
    other = s.create_account("T6 Other", currency="KES", opening=0)["id"]
    k = key()
    first = s.transfer(source, dest, 1000, k, expect=201)
    assert first["replayed"] is False
    transfers_after_first = s.transfer_count()

    replay = s.transfer(source, dest, 1000, k, expect=200)
    assert replay["id"] == first["id"], replay
    assert replay["replayed"] is True, replay
    assert len(replay["postings"]) == 2, replay
    assert s.balance(source) == 9000 and s.balance(dest) == 1000
    assert s.transfer_count() == transfers_after_first

    s.transfer(source, dest, 2000, k, expect=409)
    s.transfer(source, other, 1000, k, expect=409)
    assert s.balance(source) == 9000 and s.balance(other) == 0

    second = s.transfer(source, dest, 1000, key(), expect=201)
    assert second["id"] != first["id"], "new key must create a new transfer"
    assert s.balance(source) == 8000 and s.balance(dest) == 2000


def test_fr08_fr09_append_only_and_no_proof(s: Suite):
    source = s.create_account("T8 Source", currency="KES", opening=1000)["id"]
    dest = s.create_account("T8 Dest", currency="KES", opening=0)["id"]
    transfer = s.transfer(source, dest, 100, key())
    tid = transfer["id"]
    assert "proof" not in json.dumps(transfer).lower(), "transfer response must not include a proof certificate"

    status, body, _ = call(s.base, "PUT", f"/api/v1/transfers/{tid}", body={}, headers=s.auth_headers())
    check_problem(status, body, 405)
    status, body, _ = call(s.base, "DELETE", f"/api/v1/transfers/{tid}", headers=s.auth_headers())
    check_problem(status, body, 405)
    status, body, _ = call(s.base, "DELETE", f"/api/v1/accounts/{source}", headers=s.auth_headers())
    check_problem(status, body, 404)
    for path in (f"/api/v1/transfers/{tid}/proof", "/api/v1/proofs", "/api/v1/proofs/verify"):
        status, body, _ = s.get(path)
        check_problem(status, body, 404)
    status, body, _ = s.post("/api/v1/proofs/verify", {})
    check_problem(status, body, 404)
    assert s.balance(source) == 900 and s.balance(dest) == 100


def test_fr10_integrity(s: Suite):
    status, report, text = s.get("/api/v1/integrity")
    assert status == 200, text
    assert report["ok"] is True, report
    assert report["problems"] == [], report
    assert "certificatesChecked" not in report, report
    totals = report["totals"]
    codes = [item["currency"] for item in totals]
    assert codes == sorted(codes), f"totals not sorted: {codes}"
    accounts = s.accounts()
    expected_codes = sorted({item["currency"] for item in accounts})
    assert codes == expected_codes, f"totals codes {codes} != account currencies {expected_codes}"
    for total in totals:
        currency = total["currency"]
        in_currency = [item for item in accounts if item["currency"] == currency]
        expected_opening = sum(item["openingBalanceMinor"] for item in in_currency)
        expected_balance = sum(item["balanceMinor"] for item in in_currency)
        assert total["totalOpeningBalanceMinor"] == expected_opening, total
        assert total["totalBalanceMinor"] == expected_balance, total
        assert total["totalBalanceMinor"] == total["totalOpeningBalanceMinor"], total
    assert report["accountsChecked"] == len(accounts), report
    assert report["transfersChecked"] == s.transfer_count(), report


def test_fr11_read_endpoints(s: Suite):
    source = s.create_account("T11 Source", currency="USD", opening=5000)["id"]
    dest = s.create_account("T11 Dest", currency="USD", opening=0)["id"]
    first = s.transfer(source, dest, 100, key())
    second = s.transfer(source, dest, 200, key())
    status, items, text = s.get("/api/v1/transfers")
    assert status == 200, text
    ids = [item["id"] for item in items]
    assert ids == sorted(ids, reverse=True), f"transfers not newest first: {ids[:10]}"
    assert items[0]["id"] == second["id"] and items[1]["id"] == first["id"], items[:3]
    for item in items[:2]:
        assert "currency" in item and item["currency"] == "USD", item
        assert "postings" not in item, item
        assert "replayed" not in item, item
    status, detail, text = s.get(f"/api/v1/transfers/{first['id']}")
    assert status == 200, text
    assert detail["id"] == first["id"] and len(detail["postings"]) == 2, detail
    assert detail["replayed"] is False and detail["currency"] == "USD", detail
    assert detail["sourceAccountId"] == source and detail["destinationAccountId"] == dest, detail
    status, body, _ = s.get("/api/v1/transfers/987654")
    check_problem(status, body, 404)


def test_fr12_error_shape(s: Suite):
    status, body, _ = s.get("/api/v1/no-such-path")
    check_problem(status, body, 404)
    status, body, _ = s.post("/api/v1/accounts", raw="{not json")
    check_problem(status, body, 400)
    status, body, _ = s.post("/api/v1/accounts", {"name": "Bad", "currency": "EUR", "openingBalanceMinor": 1})
    check_problem(status, body, 400)
    status, body, _ = s.get("/api/v1/accounts/1")
    check_problem(status, body, 404)


def test_fr13_15_client_served(s: Suite):
    status, body, html = call(s.base, "GET", "/")
    assert status == 200, f"GET / -> {status}"
    assert "<title>ProofLedger</title>" in html, html[:200]
    assert "/assets/" in html, html[:200]
    assert "http://" not in html and "https://" not in html, "client HTML must not use external URLs or CDNs"
    import re

    match = re.search(r'src="(/assets/[^"]+\.js)"', html)
    assert match, "no script asset in HTML"
    asset_path = match.group(1)
    req = urllib.request.Request(s.base + asset_path)
    with urllib.request.urlopen(req, timeout=15) as response:
        assert response.status == 200, response.status
        bundle = response.read().decode("utf-8", "replace")
    assert "/api/" in bundle, "client bundle does not call the API"
    import re as _re

    cdn_pattern = _re.compile(r"https?://[^\"']*(cdn\.|unpkg\.|cdnjs|googleapis\.com|jsdelivr\.)", _re.I)
    assert not cdn_pattern.search(bundle), "client bundle must not reference CDN hosts"
    assert "proofs/verify" not in bundle, "client must not call proof endpoints"
    # Favicon or other assets may 404; only the HTML and JS asset are required.


def test_fr16_admin_panel_served(s: Suite):
    status, body, html = call(s.base, "GET", "/admin")
    assert status == 200, f"GET /admin -> {status} {html[:120]}"
    assert "<title>ProofLedger</title>" in html, html[:200]
    assert "/assets/" in html, html[:200]
    assert "http://" not in html and "https://" not in html, "admin HTML must not use external URLs or CDNs"
    import re

    match = re.search(r'src="(/assets/[^"]+\.js)"', html)
    assert match, "no script asset in admin HTML"
    req = urllib.request.Request(s.base + match.group(1))
    with urllib.request.urlopen(req, timeout=15) as response:
        assert response.status == 200, response.status
        bundle = response.read().decode("utf-8", "replace")
    assert "ProofLedger Admin" in bundle, "admin panel UI is missing from the built bundle"
    assert "Local read-only admin panel" in bundle, "admin read-only notice is missing from the built bundle"
    assert "proofs/verify" not in bundle, "admin client must not call proof endpoints"


def test_fr17_authentication(s: Suite):
    status, body, text = call(s.base, "POST", "/api/v1/auth/login",
                              body={"username": "admin", "password": "proofledger-admin"})
    assert status == 200, f"admin login -> {status} {text}"
    assert isinstance(body, dict)
    token = body["token"]
    assert token and body.get("tokenType") == "Bearer", text
    assert body["user"]["username"] == "admin" and body["user"]["role"] == "ADMIN", text
    status, me, text = call(s.base, "GET", "/api/v1/auth/me",
                           headers={"Authorization": f"Bearer {token}"})
    assert status == 200 and me["username"] == "admin", f"me -> {status} {text}"
    status, _, text = call(s.base, "POST", "/api/v1/auth/logout",
                           headers={"Authorization": f"Bearer {token}"})
    assert status == 204, f"logout -> {status} {text}"
    status, _, text = call(s.base, "GET", "/api/v1/auth/me",
                           headers={"Authorization": f"Bearer {token}"})
    assert status == 401, f"revoked token -> {status} {text}"

    status, body, text = call(s.base, "POST", "/api/v1/auth/login",
                              body={"username": "admin", "password": "wrong-password"})
    assert status == 401, f"bad password -> {status} {text}"
    assert isinstance(body, dict) and body.get("detail") == "invalid username or password", text

    status, body, text = call(s.base, "POST", "/api/v1/auth/login",
                              body={"username": "missing-user", "password": "wrong-password"})
    assert status == 401, f"unknown user -> {status} {text}"

    status, _, text = call(s.base, "GET", "/api/v1/accounts")
    assert status == 401, f"unauthenticated accounts -> {status} {text}"
    status, _, text = call(s.base, "GET", "/api/v1/accounts",
                           headers={"Authorization": "Bearer not-a-jwt"})
    assert status == 401, f"invalid token -> {status} {text}"


def test_fr18_authorization(s: Suite):
    admin_login = call(s.base, "POST", "/api/v1/auth/login",
                       body={"username": "admin", "password": "proofledger-admin"})
    assert admin_login[0] == 200, admin_login[2]
    admin_token = admin_login[1]["token"]
    demo_login = call(s.base, "POST", "/api/v1/auth/login",
                      body={"username": "demo", "password": "proofledger-demo"})
    assert demo_login[0] == 200, demo_login[2]
    demo_token = demo_login[1]["token"]

    status, body, text = call(s.base, "GET", "/api/v1/admin/users",
                             headers={"Authorization": f"Bearer {admin_token}"})
    assert status == 200 and isinstance(body, list), f"admin users -> {status} {text}"
    names = {user.get("username") for user in body}
    assert {"admin", "demo"} <= names, text
    assert all(user.get("role") in {"ADMIN", "USER"} for user in body), text

    status, _, text = call(s.base, "GET", "/api/v1/admin/users",
                          headers={"Authorization": f"Bearer {demo_token}"})
    assert status == 403, f"demo admin route -> {status} {text}"


def test_concurrency_overdraft(s: Suite):
    source = s.create_account("T10 Source", currency="KES", opening=1000)["id"]
    dest = s.create_account("T10 Dest", currency="KES", opening=0)["id"]
    results = []
    lock = threading.Lock()

    def worker():
        status, _, _ = call(
            s.base,
            "POST",
            "/api/v1/transfers",
            {"sourceAccountId": source, "destinationAccountId": dest, "amountMinor": 300},
            headers={"Idempotency-Key": key(), **s.auth_headers()},
        )
        with lock:
            results.append(status)

    threads = [threading.Thread(target=worker) for _ in range(5)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    assert results.count(201) == 3, f"expected 3 successes, got {results}"
    assert results.count(422) == 2, f"expected 2 overdraft rejections, got {results}"
    assert s.balance(source) == 100 and s.balance(dest) == 900, (s.balance(source), s.balance(dest))
    status, report, _ = s.get("/api/v1/integrity")
    assert status == 200 and report["ok"] is True, report


def test_concurrency_duplicate_key(s: Suite):
    source = s.create_account("T10B Source", currency="KES", opening=1000)["id"]
    dest = s.create_account("T10B Dest", currency="KES", opening=0)["id"]
    k = key()
    results = []
    lock = threading.Lock()

    def worker():
        status, body, _ = call(
            s.base,
            "POST",
            "/api/v1/transfers",
            {"sourceAccountId": source, "destinationAccountId": dest, "amountMinor": 100},
            headers={"Idempotency-Key": k, **s.auth_headers()},
        )
        with lock:
            results.append((status, body))

    threads = [threading.Thread(target=worker) for _ in range(4)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    statuses = [status for status, _ in results]
    assert statuses.count(201) == 1, f"expected one created, got {statuses}"
    assert all(status in (200, 201, 409) for status in statuses), statuses
    ids = {body["id"] for status, body in results if status in (200, 201) and body}
    assert len(ids) == 1, f"all successful responses must reference one transfer: {ids}"
    assert s.balance(source) == 900 and s.balance(dest) == 100, (s.balance(source), s.balance(dest))
    status, report, _ = s.get("/api/v1/integrity")
    assert status == 200 and report["ok"] is True, report


def test_extra_currency_config(s: Suite):
    status, body, text = s.get("/api/v1/currencies")
    assert status == 200, text
    assert body["defaultCurrency"] == "KES", body
    codes = [item["code"] for item in body["currencies"]]
    assert codes == ["EUR", "KES", "USD"], codes
    assert all(item["decimals"] == 2 for item in body["currencies"]), body

    eur_a = s.create_account("EUR A", currency="EUR", opening=5000)
    eur_b = s.create_account("EUR B", currency="EUR", opening=0)
    assert eur_a["currency"] == "EUR" and eur_b["currency"] == "EUR"
    transfer = s.transfer(eur_a["id"], eur_b["id"], 225, key())
    assert transfer["currency"] == "EUR", transfer
    assert s.balance(eur_a["id"]) == 4775 and s.balance(eur_b["id"]) == 225
    # EUR -> KES is rejected as cross-currency.
    status, body, _ = s.get("/api/v1/accounts?currency=KES")
    assert status == 200, body
    kes_accounts = body
    if kes_accounts:
        s.transfer(eur_a["id"], kes_accounts[0]["id"], 100, key(), expect=400)
    status, filtered, _ = s.get("/api/v1/accounts?currency=EUR")
    assert status == 200 and len(filtered) == 2 and all(a["currency"] == "EUR" for a in filtered), filtered
    status, report, _ = s.get("/api/v1/integrity")
    assert status == 200 and report["ok"] is True, report
    assert [t["currency"] for t in report["totals"]] == ["EUR"], report


def main() -> int:
    args = sys.argv[1:]
    extra = False
    if args and args[0] == "--extra-currency":
        extra = True
        args = args[1:]
    base = (args[0] if args else "http://127.0.0.1:18081").rstrip("/")
    suite = Suite(base)

    suite.login()
    if extra:
        suite.run("T-FR01-2", "extra 2-decimal currency from config", lambda: test_extra_currency_config(suite))
    else:
        tests = [
            ("T-FR01-1", "currencies KES/USD defaults and decimals", test_fr01_currencies),
            ("T-FR02", "create account defaults, USD, validation", test_fr02_accounts),
            ("T-FR03", "list and filter accounts", test_fr03_list_filter),
            ("T-FR04", "same-currency transfer shape and validation", test_fr04_transfer_shape_and_validation),
            ("T-FR05", "overdraft and balance limits", test_fr05_limits),
            ("T-FR06", "idempotent replay and conflict", test_fr06_idempotency),
            ("T-FR08/09", "append-only endpoints and no proof endpoints", test_fr08_fr09_append_only_and_no_proof),
            ("T-FR10", "integrity per currency", test_fr10_integrity),
            ("T-FR11", "transfer read endpoints", test_fr11_read_endpoints),
            ("T-FR12", "ProblemDetail error shapes", test_fr12_error_shape),
            ("T-FR13/15", "built React client served at /", test_fr13_15_client_served),
            ("T-FR16", "read-only admin panel served at /admin", test_fr16_admin_panel_served),
            ("T-FR07/10", "concurrent transfers cannot overdraw", test_concurrency_overdraft),
            ("T-FR06", "concurrent duplicate key posts once", test_concurrency_duplicate_key),
        ]
        for test_id, name, fn in tests:
            suite.run(test_id, name, lambda fn=fn: fn(suite))

    print(f"\n{suite.passed} passed, {len(suite.failed)} failed")
    for test_id, name, message in suite.failed:
        print(f"  FAILED {test_id} {name}: {message}")
    return 1 if suite.failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
