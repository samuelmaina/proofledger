import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api, type Account, type Integrity, type Transfer, type TransferSummary } from './api';
import AdminPanel from './AdminPanel';
import { formatMinor, parseMajorToMinor } from './money';
import { destinationOptions, IdempotencyKeyStore } from './transfer';

export default function App() {
  const path = window.location.pathname.replace(/\/+$/, '');
  return path === '/admin' ? <AdminPanel /> : <LedgerApp />;
}

function LedgerApp() {
  const [currencies, setCurrencies] = useState<string[]>([]);
  const [defaultCurrency, setDefaultCurrency] = useState('KES');
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [transfers, setTransfers] = useState<Transfer[]>([]);
  const [integrity, setIntegrity] = useState<Integrity | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [accountName, setAccountName] = useState('');
  const [accountCurrency, setAccountCurrency] = useState('');
  const [openingText, setOpeningText] = useState('0');
  const [accountError, setAccountError] = useState<string | null>(null);

  const [sourceId, setSourceId] = useState<number | null>(null);
  const [destinationId, setDestinationId] = useState<number | null>(null);
  const [amountText, setAmountText] = useState('');
  const [transferError, setTransferError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const keyStore = useRef(new IdempotencyKeyStore());
  const replayedIds = useRef<Set<number>>(new Set());

  const refresh = useCallback(async () => {
    const [accountList, summaryList, integrityReport] = await Promise.all([
      api.getAccounts(),
      api.getTransfers(),
      api.getIntegrity(),
    ]);
    const detailed = await Promise.all(
      summaryList.map((summary: TransferSummary) => api.getTransfer(summary.id)),
    );
    setAccounts(accountList);
    setTransfers(detailed);
    setIntegrity(integrityReport);
  }, []);

  useEffect(() => {
    let active = true;
    async function init() {
      try {
        const catalogue = await api.getCurrencies();
        if (!active) return;
        setCurrencies(catalogue.currencies.map((item) => item.code));
        setDefaultCurrency(catalogue.defaultCurrency);
        setAccountCurrency(catalogue.defaultCurrency);
        await refresh();
      } catch (err) {
        if (active) setError(err instanceof Error ? err.message : 'Could not load data.');
      }
    }
    void init();
    return () => {
      active = false;
    };
  }, [refresh]);

  const destinations = useMemo(
    () => destinationOptions(accounts, sourceId),
    [accounts, sourceId],
  );

  const selectedSource = accounts.find((account) => account.id === sourceId) ?? null;

  async function handleCreateAccount(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setAccountError(null);
    setError(null);
    const name = accountName.trim();
    if (name.length < 1 || name.length > 80) {
      setAccountError('Name must be 1 to 80 characters.');
      return;
    }
    const openingMinor = parseMajorToMinor(openingText);
    if (openingMinor === null) {
      setAccountError('Enter an amount with at most 2 decimal places, for example 25.50.');
      return;
    }
    const currency = accountCurrency || defaultCurrency;
    if (!currencies.includes(currency)) {
      setAccountError('Choose an enabled currency.');
      return;
    }
    try {
      const created = await api.createAccount({ name, currency, openingBalanceMinor: openingMinor });
      setAccountName('');
      setOpeningText('0');
      setNotice(`Account #${created.id} created in ${created.currency}.`);
      await refresh();
    } catch (err) {
      setAccountError(err instanceof Error ? err.message : 'Could not create the account.');
    }
  }

  async function handleCreateTransfer(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setTransferError(null);
    setError(null);
    if (sourceId === null || destinationId === null) {
      setTransferError('Choose a source and a destination account.');
      return;
    }
    const allowed = destinations.some((account) => account.id === destinationId);
    if (!allowed) {
      setTransferError('Destination must be another account in the same currency.');
      return;
    }
    const amountMinor = parseMajorToMinor(amountText);
    if (amountMinor === null || amountMinor <= 0) {
      setTransferError('Enter a positive amount with at most 2 decimal places.');
      return;
    }
    const request = { sourceAccountId: sourceId, destinationAccountId: destinationId, amountMinor };
    const key = keyStore.current.keyFor(request);
    setSubmitting(true);
    try {
      const transfer = await api.createTransfer(key, request);
      // The attempt finished; the next submit is a new attempt and needs a new key.
      keyStore.current.complete();
      if (transfer.replayed) {
        replayedIds.current.add(transfer.id);
        setNotice(`Replayed transfer #${transfer.id}. It was already recorded, so no new entries were added.`);
      } else {
        replayedIds.current.delete(transfer.id);
        setNotice(`Transfer #${transfer.id} posted in ${transfer.currency}.`);
      }
      setAmountText('');
      await refresh();
    } catch (err) {
      setTransferError(err instanceof Error ? err.message : 'Could not post the transfer.');
      // Keep the same key so a retry of this exact request is idempotent.
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="app">
      <header className="topbar">
        <h1>ProofLedger</h1>
        <div className="topbar-actions">
          <p className="badge-test-money">Test money only</p>
          <a href="/admin">Admin panel</a>
        </div>
      </header>

      <p className="claim">
        Core balance math is checked with JML contracts and OpenJML. Each transaction is
        verified from the append-only ledger.
      </p>

      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}
      {notice && (
        <p className="notice" role="status" aria-live="polite">
          {notice}
        </p>
      )}

      <main className="grid">
        <section aria-labelledby="summary-heading" className="card">
          <h2 id="summary-heading">Summary</h2>
          {integrity === null ? (
            <p>Loading integrity…</p>
          ) : (
            <>
              <p
                className={`integrity ${integrity.ok ? 'integrity-ok' : 'integrity-bad'}`}
                role="status"
                aria-live="polite"
              >
                {integrity.ok
                  ? 'Integrity: OK'
                  : `Integrity: FAILED (${integrity.problems.length} problem${integrity.problems.length === 1 ? '' : 's'})`}
              </p>
              {!integrity.ok && (
                <ul className="problems">
                  {integrity.problems.map((problem, index) => (
                    <li key={index}>{problem}</li>
                  ))}
                </ul>
              )}
              <p>Accounts: {integrity.accountsChecked}</p>
              <p>Transfers: {integrity.transfersChecked}</p>
              <table className="totals">
                <caption>Totals per currency (never combined)</caption>
                <thead>
                  <tr>
                    <th scope="col">Currency</th>
                    <th scope="col">Total balance</th>
                    <th scope="col">Total opening</th>
                  </tr>
                </thead>
                <tbody>
                  {integrity.totals.map((total) => (
                    <tr key={total.currency}>
                      <th scope="row">{total.currency}</th>
                      <td>{formatMinor(total.totalBalanceMinor, total.currency)}</td>
                      <td>{formatMinor(total.totalOpeningBalanceMinor, total.currency)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </>
          )}
        </section>

        <section aria-labelledby="accounts-heading" className="card">
          <h2 id="accounts-heading">Accounts</h2>
          <ul className="accounts">
            {accounts.map((account) => (
              <li key={account.id}>
                <span className="account-name">
                  #{account.id} {account.name}
                </span>
                <span>{account.currency}</span>
                <span>{formatMinor(account.balanceMinor, account.currency)}</span>
                <span className="muted">
                  opening {formatMinor(account.openingBalanceMinor, account.currency)}
                </span>
              </li>
            ))}
            {accounts.length === 0 && <li>No accounts yet.</li>}
          </ul>

          <form onSubmit={handleCreateAccount} aria-label="Create account" noValidate>
            <h3>Create account</h3>
            <label htmlFor="account-name">Account name</label>
            <input
              id="account-name"
              value={accountName}
              onChange={(event) => setAccountName(event.target.value)}
              maxLength={120}
              required
            />
            <label htmlFor="account-currency">Currency</label>
            <select
              id="account-currency"
              value={accountCurrency || defaultCurrency}
              onChange={(event) => setAccountCurrency(event.target.value)}
            >
              {currencies.map((code) => (
                <option key={code} value={code}>
                  {code}
                </option>
              ))}
            </select>
            <label htmlFor="account-opening">Opening balance (major units)</label>
            <input
              id="account-opening"
              inputMode="decimal"
              value={openingText}
              onChange={(event) => setOpeningText(event.target.value)}
            />
            {accountError && (
              <p className="field-error" role="alert">
                {accountError}
              </p>
            )}
            <button type="submit">Create account</button>
          </form>
        </section>

        <section aria-labelledby="transfer-heading" className="card">
          <h2 id="transfer-heading">Transfer</h2>
          <form onSubmit={handleCreateTransfer} aria-label="Create transfer" noValidate>
            <label htmlFor="transfer-source">Source account</label>
            <select
              id="transfer-source"
              value={sourceId === null ? '' : String(sourceId)}
              onChange={(event) => {
                const next = event.target.value === '' ? null : Number(event.target.value);
                setSourceId(next);
                setDestinationId(null);
              }}
            >
              <option value="">Choose source</option>
              {accounts.map((account) => (
                <option key={account.id} value={account.id}>
                  #{account.id} {account.name} ({account.currency}) — {formatMinor(account.balanceMinor, account.currency)}
                </option>
              ))}
            </select>
            <label htmlFor="transfer-destination">Destination account (same currency)</label>
            <select
              id="transfer-destination"
              value={destinationId === null ? '' : String(destinationId)}
              onChange={(event) => setDestinationId(event.target.value === '' ? null : Number(event.target.value))}
              disabled={sourceId === null}
            >
              <option value="">Choose destination</option>
              {destinations.map((account) => (
                <option key={account.id} value={account.id}>
                  #{account.id} {account.name} ({account.currency})
                </option>
              ))}
            </select>
            {selectedSource && destinations.length === 0 && (
              <p className="muted">No other account in {selectedSource.currency} yet.</p>
            )}
            <label htmlFor="transfer-amount">Amount (major units)</label>
            <input
              id="transfer-amount"
              inputMode="decimal"
              value={amountText}
              onChange={(event) => setAmountText(event.target.value)}
            />
            {transferError && (
              <p className="field-error" role="alert">
                {transferError}
              </p>
            )}
            <button type="submit" disabled={submitting}>
              {submitting ? 'Posting…' : 'Post transfer'}
            </button>
          </form>
        </section>

        <section aria-labelledby="activity-heading" className="card">
          <h2 id="activity-heading">Transfer activity</h2>
          <ul className="activity">
            {transfers.map((transfer) => (
              <li key={transfer.id}>
                <div className="transfer-head">
                  <strong>Transfer #{transfer.id}</strong>{' '}
                  <span>
                    {formatMinor(transfer.amountMinor, transfer.currency)} ({transfer.currency})
                  </span>{' '}
                  <span className="muted">
                    account #{transfer.sourceAccountId} to #{transfer.destinationAccountId}
                  </span>{' '}
                  {replayedIds.current.has(transfer.id) && <span className="replayed">Replayed</span>}
                </div>
                <ul className="entries">
                  {transfer.postings.map((posting, index) => (
                    <li key={index}>
                      {posting.direction} account #{posting.accountId}{' '}
                      {formatMinor(posting.amountMinor, transfer.currency)}
                      {posting.direction === 'DEBIT' ? ' (destination)' : ' (source)'}
                    </li>
                  ))}
                </ul>
              </li>
            ))}
            {transfers.length === 0 && <li>No transfers yet.</li>}
          </ul>
        </section>

        <section aria-labelledby="verification-heading" className="card">
          <h2 id="verification-heading">Verification</h2>
          <p>
            Every posted transfer is recorded in the append-only ledger as one DEBIT entry to the
            destination and one CREDIT entry to the source in the same currency. Balances and
            per-currency totals are derived from opening balances plus ledger entries. The integrity
            check recalculates them and reconciles each currency separately.
          </p>
          <p>
            Core balance arithmetic is checked in plain Java with JML contracts and OpenJML. This is
            a code-correctness proof, not a proof certificate for each transaction.
          </p>
          <p>
            There is no proof certificate or proof inspector. The live integrity badge in the summary
            shows the current result from <code>GET /api/integrity</code>.
          </p>
        </section>
      </main>
    </div>
  );
}
