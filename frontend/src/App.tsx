import { Suspense, lazy, useCallback, useEffect, useMemo, useState } from 'react';
import { api, type Account, type AuthUser, type CurrencyItem, type Integrity, type Transfer, type TransferSummary } from './api';
import { applyTheme, persistTheme, readStoredAccent, readStoredTheme } from './theme';
import { destinationOptions } from './transfer';
import { getStoredToken, setStoredToken } from './api';
import AppHeader, { Footer } from './AppHeader';
import LoginPage from './LoginPage';
import ForbiddenPage from './ForbiddenPage';
const AdminScene = lazy(() => import('./AdminScene'));

function formatMinor(amountMinor: number, currency: string): string {
  const major = amountMinor / 100;
  if (currency === 'USD') {
    return `$ ${major.toFixed(2)}`;
  }
  if (currency === 'KES') {
    return `KSh ${major.toFixed(2)}`;
  }
  return `${currency} ${major.toFixed(2)}`;
}

function randomIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

export default function App() {
  const [session, setSession] = useState<AuthUser | null>(null);
  const [checking, setChecking] = useState(() => Boolean(getStoredToken()));

  useEffect(() => {
    const handler = () => setSession(null);
    window.addEventListener('proofledger:unauthorized', handler);
    return () => window.removeEventListener('proofledger:unauthorized', handler);
  }, []);

  useEffect(() => {
    applyTheme(readStoredTheme(), readStoredAccent());
  }, []);

  useEffect(() => {
    const token = getStoredToken();
    if (!token) {
      setChecking(false);
      return;
    }
    let cancelled = false;
    api
      .me()
      .then((user) => {
        if (!cancelled) setSession(user);
      })
      .catch(() => {
        if (!cancelled) {
          setStoredToken(null);
          setSession(null);
        }
      })
      .finally(() => {
        if (!cancelled) setChecking(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  async function handleLogin(username: string, password: string): Promise<void> {
    const result = await api.login(username, password);
    setStoredToken(result.token);
    persistTheme(readStoredTheme(), readStoredAccent());
    setSession(result.user);
  }

  async function handleLogout(): Promise<void> {
    try {
      await api.logout();
    } catch {
      // The local session is cleared regardless of the server response.
    }
    setStoredToken(null);
    setSession(null);
  }

  if (checking) {
    return (
      <div className="app flex min-h-screen items-center justify-center">
        <div className="card flex items-center gap-3 px-6 py-5">
          <span className="spinner" aria-hidden="true" />
          <span>Checking session…</span>
        </div>
      </div>
    );
  }

  if (!session) {
    return <LoginPage onLogin={handleLogin} />;
  }

  if (window.location.pathname.startsWith('/admin')) {
    if (session.role !== 'ADMIN') {
      return <ForbiddenPage session={session} onLogout={handleLogout} />;
    }
    return <AdminPanel session={session} onLogout={handleLogout} />;
  }

  return <LedgerApp session={session} onLogout={handleLogout} />;
}

function LedgerApp({ session, onLogout }: { session: AuthUser; onLogout: () => void }) {
  const [currencies, setCurrencies] = useState<Record<string, number>>({});
  const [defaultCurrency, setDefaultCurrency] = useState('KES');
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [transfers, setTransfers] = useState<TransferSummary[]>([]);
  const [integrity, setIntegrity] = useState<Integrity | null>(null);
  const [sourceId, setSourceId] = useState<number | null>(null);
  const [destinationId, setDestinationId] = useState<number | null>(null);
  const [amount, setAmount] = useState('');
  const [accountName, setAccountName] = useState('');
  const [accountCurrency, setAccountCurrency] = useState('');
  const [accountOpening, setAccountOpening] = useState('0.00');
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const source = accounts.find((account) => account.id === sourceId) ?? null;
  const destination = accounts.find((account) => account.id === destinationId) ?? null;
  const sourceCurrency = source?.currency;
  const destinationCurrency = destination?.currency;
  const sameCurrency = Boolean(sourceCurrency && destinationCurrency && sourceCurrency === destinationCurrency);
  const destinations = useMemo(() => destinationOptions(accounts, sourceId), [accounts, sourceId]);

  const totals = useMemo(() => {
    const result = new Map<string, { opening: number; current: number }>();
    for (const account of accounts) {
      const current = result.get(account.currency) ?? { opening: 0, current: 0 };
      current.opening += account.openingBalanceMinor;
      current.current += account.balanceMinor;
      result.set(account.currency, current);
    }
    return [...result.entries()];
  }, [accounts]);

  const summaryTotals = integrity?.totals?.length
    ? integrity.totals.map((total) => [
        total.currency,
        { opening: total.totalOpeningBalanceMinor, current: total.totalBalanceMinor },
      ] as [string, { opening: number; current: number }])
    : totals;

  async function refreshAll() {
    const [currencyResponse, accountList, transferList, integrityResponse] = await Promise.all([
      api.getCurrencies(),
      api.getAccounts(),
      api.getTransfers(),
      api.getIntegrity(),
    ]);
    const currencyMap: Record<string, number> = {};
    for (const currency of currencyResponse.currencies) {
      currencyMap[currency.code] = currency.decimals;
    }
    setCurrencies(currencyMap);
    setDefaultCurrency(currencyResponse.defaultCurrency);
    setAccounts(accountList);
    setTransfers(transferList);
    setIntegrity(integrityResponse);
    if (!accountCurrency) {
      setAccountCurrency(currencyResponse.defaultCurrency);
    }
  }

  useEffect(() => {
    let cancelled = false;
    refreshAll()
      .then(() => {
        if (!cancelled) setError(null);
      })
      .catch((err) => {
        if (!cancelled) setError(err instanceof Error ? err.message : 'Could not load ledger data.');
      });
    return () => {
      cancelled = true;
    };
  }, []);

  async function createAccount(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const openingBalanceMinor = Math.round(Number(accountOpening) * 100);
      await api.createAccount({
        name: accountName.trim(),
        currency: accountCurrency,
        openingBalanceMinor,
      });
      await refreshAll();
      setAccountName('');
      setAccountOpening('0.00');
      setMessage('Account created.');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not create account.');
    } finally {
      setBusy(false);
    }
  }

  async function createTransfer(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (sourceId === null || destinationId === null || !amount) {
      setError('Choose both accounts and an amount.');
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      await api.createTransfer(randomIdempotencyKey(), {
        sourceAccountId: sourceId,
        destinationAccountId: destinationId,
        amountMinor: Math.round(Number(amount) * 100),
      });
      await refreshAll();
      setAmount('');
      setMessage('Transfer posted.');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not post transfer.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="app">
      <AppHeader session={session} onLogout={onLogout} />
      <main className="grid gap-5 lg:grid-cols-[1.05fr_0.95fr]">
        <section className="space-y-5">
          <div className="card">
            <div className="mb-3 flex items-start justify-between gap-3">
              <div>
                <h2 className="text-xl font-bold tracking-tight">Summary</h2>
                <p className="text-sm opacity-70">Totals are calculated separately for each currency.</p>
              </div>
              <span className={integrity?.ok ? 'integrity integrity-ok' : 'integrity integrity-bad'}>
                {integrity
                  ? integrity.ok
                    ? 'Integrity: OK'
                    : `Integrity: FAILED (${integrity.problems.length} problem${integrity.problems.length === 1 ? '' : 's'})`
                  : 'Checking…'}
              </span>
            </div>
            <div className="grid gap-3 sm:grid-cols-2">
              {summaryTotals.map(([currency, totals]) => (
                <div key={currency} className="metric-card">
                  <p className="text-xs font-bold uppercase tracking-wider opacity-70">{currency}</p>
                  <p className="mt-1 text-lg font-bold">
                    {formatMinor(totals.current, currency)}
                  </p>
                  <p className="mt-1 text-xs opacity-65">
                    Opening {formatMinor(totals.opening, currency)} · {accounts.filter((account) => account.currency === currency).length} accounts
                  </p>
                </div>
              ))}
              {totals.length === 0 && <p className="muted">No accounts yet.</p>}
            </div>
            <div className="mt-4 grid gap-3 text-sm sm:grid-cols-3">
              <div>
                <p className="opacity-65">Accounts</p>
                <p className="font-bold">{accounts.length}</p>
              </div>
              <div>
                <p className="opacity-65">Transfers</p>
                <p className="font-bold">{transfers.length}</p>
              </div>
              <div>
                <p className="opacity-65">Checks</p>
                <p className="font-bold">
                  {integrity ? `${integrity.transfersChecked} transfers, ${integrity.accountsChecked} accounts` : '—'}
                </p>
              </div>
            </div>
          </div>

          <div className="card">
            <h2 className="text-xl font-bold tracking-tight">Accounts</h2>
            <p className="text-sm opacity-70">
              Each account has one currency. Opening balances are fixed at creation.
            </p>
            <form className="mt-4 grid gap-3 sm:grid-cols-[1fr_auto_auto_auto]" onSubmit={createAccount}>
              <label className="sr-only" htmlFor="account-name">
                Account name
              </label>
              <input
                id="account-name"
                className="input"
                value={accountName}
                onChange={(event) => setAccountName(event.target.value)}
                placeholder="Account name"
                maxLength={80}
                required
              />
              {Object.keys(currencies).length > 0 ? (
                <>
                  <label className="sr-only" htmlFor="account-currency">
                    Currency
                  </label>
                  <select
                    id="account-currency"
                    className="input"
                    value={accountCurrency || defaultCurrency}
                    onChange={(event) => setAccountCurrency(event.target.value)}
                  >
                    {Object.keys(currencies).map((currency) => (
                      <option key={currency} value={currency}>
                        {currency}
                      </option>
                    ))}
                  </select>
                </>
              ) : (
                <p className="muted">Loading currencies…</p>
              )}
              <label className="sr-only" htmlFor="account-opening">
                Opening balance
              </label>
              <input
                id="account-opening"
                className="input"
                inputMode="decimal"
                value={accountOpening}
                onChange={(event) => setAccountOpening(event.target.value)}
                placeholder="Opening balance"
                required
              />
              <button type="submit" className="btn-primary" disabled={busy}>
                Add account
              </button>
            </form>

            <ul className="mt-4 grid gap-2" aria-label="Accounts">
              {accounts.map((account) => (
                <li key={account.id} className="account-item">
                  <div className="min-w-0">
                    <p className="truncate font-semibold">{account.name}</p>
                    <p className="text-xs opacity-65">
                      #{account.id} · opened {formatMinor(account.openingBalanceMinor, account.currency)}
                    </p>
                  </div>
                  <div className="text-right">
                    <p className="font-bold">{formatMinor(account.balanceMinor, account.currency)}</p>
                    <p className="text-xs opacity-65">{account.currency}</p>
                  </div>
                </li>
              ))}
              {accounts.length === 0 && <li className="muted">No accounts yet.</li>}
            </ul>
          </div>
        </section>

        <section className="space-y-5">
          <div className="card">
            <h2 className="text-xl font-bold tracking-tight">Transfer</h2>
            <p className="text-sm opacity-70">
              Transfers only between accounts with the same currency. Amounts are in major units and
              stored as minor units.
            </p>
            <form className="mt-4 space-y-3" onSubmit={createTransfer}>
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block">
                  <span className="label">Source account</span>
                  <select
                    className="input"
                    value={sourceId === null ? '' : String(sourceId)}
                    onChange={(event) => setSourceId(event.target.value === '' ? null : Number(event.target.value))}
                    required
                  >
                    <option value="">Choose source</option>
                    {accounts.map((account) => (
                      <option key={account.id} value={account.id}>
                        #{account.id} {account.name} ({account.currency}) — {formatMinor(account.balanceMinor, account.currency)}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="block">
                  <span className="label">Destination account (same currency)</span>
                  <select
                    className="input"
                    value={destinationId === null ? '' : String(destinationId)}
                    onChange={(event) => setDestinationId(event.target.value === '' ? null : Number(event.target.value))}
                    required
                  >
                    <option value="">Choose destination</option>
                    {destinations.map((account) => (
                      <option key={account.id} value={account.id}>
                        #{account.id} {account.name} ({account.currency})
                      </option>
                    ))}
                  </select>
                </label>
              </div>
              <label className="block">
                <span className="label">Amount (major units)</span>
                <input
                  className="input"
                  inputMode="decimal"
                  value={amount}
                  onChange={(event) => setAmount(event.target.value)}
                  placeholder="0.00"
                  required
                />
              </label>
              {sourceCurrency && destinationCurrency && !sameCurrency && (
                <p className="alert" role="alert">
                  Cross-currency transfer rejected: {sourceCurrency} to {destinationCurrency}.
                </p>
              )}
              <button type="submit" className="btn-primary" disabled={busy || !sameCurrency}>
                Post transfer
              </button>
            </form>
            {(message || error) && (
              <p className={error ? 'alert mt-3' : 'notice mt-3'} role={error ? 'alert' : 'status'}>
                {error ?? message}
              </p>
            )}
          </div>

          <div className="card">
            <h2 className="text-xl font-bold tracking-tight">Transfer activity</h2>
            <p className="text-sm opacity-70">
              Each transfer posts one DEBIT to the source and one CREDIT to the destination.
            </p>
            <ol className="mt-4 space-y-2" aria-label="Transfer activity">
              {transfers.map((transfer) => (
                <li key={transfer.id} className="activity-item">
                  <div>
                    <p className="font-semibold">
                      {formatMinor(transfer.amountMinor, transfer.currency)} · {transfer.currency}
                    </p>
                    <p className="text-xs opacity-65">
                      #{transfer.id} · from {transfer.sourceAccountId} to {transfer.destinationAccountId}
                    </p>
                  </div>

                </li>
              ))}
              {transfers.length === 0 && <li className="muted">No transfers yet.</li>}
            </ol>
          </div>

          <div className="card">
            <h2 className="text-xl font-bold tracking-tight">Verification</h2>
            <p className="text-sm opacity-70">
              The API recalculates every balance from opening balances plus ledger entries and
              reconciles each currency separately. Core balance math is checked with JML contracts
              and OpenJML.
            </p>
            {integrity?.problems?.length ? (
              <ul className="mt-3 list-disc space-y-1 pl-5 text-sm">
                {integrity.problems.map((problem, index) => (
                  <li key={index}>{problem}</li>
                ))}
              </ul>
            ) : null}
          </div>
        </section>
      </main>
      <Footer />
    </div>
  );
}

interface AdminPanelProps {
  session: AuthUser;
  onLogout: () => void;
}

function AdminPanel({ session, onLogout }: AdminPanelProps) {
  const [currencies, setCurrencies] = useState<CurrencyItem[]>([]);
  const [defaultCurrency, setDefaultCurrency] = useState('');
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [transfers, setTransfers] = useState<Transfer[]>([]);
  const [integrity, setIntegrity] = useState<Integrity | null>(null);
  const [users, setUsers] = useState<AuthUser[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [newUsername, setNewUsername] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [newRole, setNewRole] = useState<'ADMIN' | 'USER'>('USER');
  const [creatingUser, setCreatingUser] = useState(false);
  const [userMessage, setUserMessage] = useState<string | null>(null);


  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const catalogue = await api.getCurrencies();
      const [accountList, transferSummaries, integrityReport, userList] = await Promise.all([
        api.getAccounts(),
        api.getTransfers(),
        api.getIntegrity(),
        api.getAdminUsers(),
      ]);
      const detailed = await Promise.all(transferSummaries.map((summary) => api.getTransfer(summary.id)));
      setCurrencies(catalogue.currencies);
      setDefaultCurrency(catalogue.defaultCurrency);
      setAccounts(accountList);
      setTransfers(detailed);
      setIntegrity(integrityReport);
      setUsers(userList);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not load admin data.');
    } finally {
      setLoading(false);
    }
  }, []);

  async function handleCreateUser(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setCreatingUser(true);
    setUserMessage(null);
    try {
      const created = await api.createUser({
        username: newUsername,
        password: newPassword,
        role: newRole,
      });
      setUsers((current) => [...current, created].sort((a, b) => a.id - b.id));
      setNewUsername('');
      setNewPassword('');
      setNewRole('USER');
      setUserMessage(`Created user ${created.username}.`);
    } catch (err) {
      setUserMessage(err instanceof Error ? err.message : 'Could not create user.');
    } finally {
      setCreatingUser(false);
    }
  }

  useEffect(() => {
    void loadData();
  }, [loadData]);

  return (
    <div className="app">
      <AppHeader session={session} onLogout={onLogout} adminView />
      <nav className="admin-nav card" aria-label="Admin sections">
        <a href="#overview">Overview</a>
        <a href="#integrity">Integrity</a>
        <a href="#currencies">Currencies</a>
        <a href="#accounts">Accounts</a>
        <a href="#transfers">Transfers</a>
        <a href="#users">Users</a>
      </nav>
      <main className="space-y-5">
        <section className="card" id="overview">
          <div className="admin-hero">
            <Suspense fallback={null}>
              <AdminScene />
            </Suspense>
            <div>
              <h2 className="text-xl font-bold tracking-tight">Read-only overview</h2>
          <p className="notice mt-2" role="status">
            Local read-only admin panel. Ledger data and the local user list are read-only. Admin
            access is required.
          </p>
          <p className="mt-2 text-sm opacity-70">
            This panel never posts transfers or changes ledger data. It only reads accounts,
            transfers, integrity, and local users.
          </p>
            </div>
          </div>
        </section>

        <section className="card" id="integrity">
          <div className="mb-3 flex items-center justify-between gap-3">
            <h3 className="text-lg font-bold tracking-tight">Integrity</h3>
            <button type="button" className="btn-secondary compact" onClick={() => void loadData()} disabled={loading}>
              {loading ? 'Refreshing…' : 'Refresh data'}
            </button>
          </div>
          {integrity === null ? (
            <p>Loading integrity…</p>
          ) : (
            <>
              <span className={integrity.ok ? 'integrity integrity-ok' : 'integrity integrity-bad'}>
                {integrity.ok
                  ? 'Integrity: OK'
                  : `Integrity: FAILED (${integrity.problems.length} problem${integrity.problems.length === 1 ? '' : 's'})`}
              </span>
              {!integrity.ok && (
                <ul className="mt-3 list-disc space-y-1 pl-5 text-sm">
                  {integrity.problems.map((problem, index) => (
                    <li key={index}>{problem}</li>
                  ))}
                </ul>
              )}
              <div className="mt-3 grid gap-2 text-sm">
                <p>Accounts checked: {integrity.accountsChecked}</p>
                <p>Transfers checked: {integrity.transfersChecked}</p>
                <p>Problems: {integrity.problems.length}</p>
              </div>
              <div className="table-scroll mt-3">
                <table className="data-table" aria-label="Totals per currency">
                  <caption>Totals per currency (never combined)</caption>
                  <thead>
                    <tr>
                      <th>Currency</th>
                      <th>Total balance</th>
                      <th>Total opening</th>
                    </tr>
                  </thead>
                  <tbody>
                    {integrity.totals.map((total) => (
                      <tr key={total.currency}>
                        <td>{total.currency}</td>
                        <td>{formatMinor(total.totalBalanceMinor, total.currency)}</td>
                        <td>{formatMinor(total.totalOpeningBalanceMinor, total.currency)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="currency-chart" aria-label="Balance by currency chart">
                {integrity.totals.map((total) => {
                  const max = Math.max(...integrity.totals.map((item) => item.totalBalanceMinor), 1);
                  const width = Math.max(4, (total.totalBalanceMinor / max) * 100);
                  return (
                    <div className="currency-bar-row" key={total.currency}>
                      <span>{total.currency}</span>
                      <div className="currency-bar-track">
                        <div className="currency-bar-fill" style={{ width: `${width}%` }} />
                      </div>
                      <span>{formatMinor(total.totalBalanceMinor, total.currency)}</span>
                    </div>
                  );
                })}
              </div>
            </>
          )}
        </section>

        <section className="card" id="currencies">
          <h3 className="text-lg font-bold tracking-tight">Currencies</h3>
          <p className="mt-1 text-sm opacity-65">Default currency: {defaultCurrency || 'Loading…'}</p>
          <div className="table-scroll mt-3">
            <table className="data-table">
              <caption>Enabled currencies</caption>
              <thead>
                <tr>
                  <th>Currency</th>
                  <th>Decimals</th>
                </tr>
              </thead>
              <tbody>
                {currencies.map((currency) => (
                  <tr key={currency.code}>
                    <td>{currency.code}</td>
                    <td>{currency.decimals}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>

        <section className="card" id="accounts">
          <h3 className="text-lg font-bold tracking-tight">Accounts</h3>
          <div className="table-scroll mt-3">
            <table className="data-table">
              <caption>All accounts</caption>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Name</th>
                  <th>Currency</th>
                  <th>Opening</th>
                  <th>Balance</th>
                  <th>Version</th>
                  <th>Created at</th>
                </tr>
              </thead>
              <tbody>
                {accounts.map((account) => (
                  <tr key={account.id}>
                    <td>#{account.id}</td>
                    <td>{account.name}</td>
                    <td>{account.currency}</td>
                    <td>{formatMinor(account.openingBalanceMinor, account.currency)}</td>
                    <td>{formatMinor(account.balanceMinor, account.currency)}</td>
                    <td>{account.version}</td>
                    <td>{account.createdAt}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="currency-chart" aria-label="Account balances chart">
            {accounts.map((account) => {
              const max = Math.max(...accounts.map((item) => item.balanceMinor), 1);
              const width = Math.max(4, (account.balanceMinor / max) * 100);
              return (
                <div className="currency-bar-row" key={account.id} title={formatMinor(account.balanceMinor, account.currency)}>
                  <span>#{account.id}</span>
                  <div className="currency-bar-track">
                    <div className="currency-bar-fill" style={{ width: `${width}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
        </section>

        <section className="card" id="transfers">
          <h3 className="text-lg font-bold tracking-tight">Transfer activity</h3>
          <div className="table-scroll mt-3">
            <table className="data-table">
              <caption>All transfers and ledger entries</caption>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Currency</th>
                  <th>Amount</th>
                  <th>Source</th>
                  <th>Destination</th>
                  <th>Created at</th>
                  <th>Entries</th>
                </tr>
              </thead>
              <tbody>
                {transfers.map((transfer) => (
                  <tr key={transfer.id}>
                    <td>#{transfer.id}</td>
                    <td>{transfer.currency}</td>
                    <td>{formatMinor(transfer.amountMinor, transfer.currency)}</td>
                    <td>#{transfer.sourceAccountId}</td>
                    <td>#{transfer.destinationAccountId}</td>
                    <td>{transfer.createdAt}</td>
                    <td>
                      <ul className="entries">
                        {transfer.postings.map((posting, index) => (
                          <li key={index}>
                            {posting.direction} account #{posting.accountId} {formatMinor(posting.amountMinor, transfer.currency)}
                          </li>
                        ))}
                      </ul>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>

        <section className="card" id="users">
          <div className="flex items-center justify-between gap-3">
            <h3 className="text-lg font-bold tracking-tight">Local users</h3>

          </div>
          <p className="text-sm opacity-70">
            Administrators can create local users here. Passwords must be at least 12 characters.
          </p>
          <form className="mt-3 grid gap-3 rounded-xl border border-[var(--border)] p-4" onSubmit={(event) => void handleCreateUser(event)}>
            <div className="grid gap-3 md:grid-cols-3">
              <label className="grid gap-1 text-sm">
                <span>Username</span>
                <input
                  className="input"
                  value={newUsername}
                  onChange={(event) => setNewUsername(event.target.value)}
                  placeholder="new.user"
                  autoComplete="off"
                  required
                />
              </label>
              <label className="grid gap-1 text-sm">
                <span>Password</span>
                <input
                  className="input"
                  type="password"
                  value={newPassword}
                  onChange={(event) => setNewPassword(event.target.value)}
                  placeholder="At least 12 characters"
                  autoComplete="new-password"
                  required
                />
              </label>
              <label className="grid gap-1 text-sm">
                <span>Role</span>
                <select className="input" value={newRole} onChange={(event) => setNewRole(event.target.value as 'ADMIN' | 'USER')}>
                  <option value="USER">User</option>
                  <option value="ADMIN">Admin</option>
                </select>
              </label>
            </div>
            <div className="flex flex-wrap items-center gap-3">
              <button type="submit" className="btn-primary" disabled={creatingUser}>
                {creatingUser ? 'Creating…' : 'Create user'}
              </button>
              {userMessage && <span className="text-sm opacity-80">{userMessage}</span>}
            </div>
          </form>
          <div className="table-scroll mt-3">
            <table className="data-table">
              <caption>Local users</caption>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Username</th>
                  <th>Role</th>
                  <th>Enabled</th>
                  <th>Created at</th>
                </tr>
              </thead>
              <tbody>
                {users.map((user) => (
                  <tr key={user.id}>
                    <td>{user.id}</td>
                    <td>{user.username}</td>
                    <td>{user.role}</td>
                    <td>{user.enabled ? 'Yes' : 'No'}</td>
                    <td>{user.createdAt}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>

        {error && (
          <p className="alert" role="alert">
            {error}
          </p>
        )}
      </main>
      <Footer />
    </div>
  );
}

export { AdminPanel };
