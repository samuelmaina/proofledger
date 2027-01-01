import { useCallback, useEffect, useState } from 'react';
import { api, type Account, type CurrencyItem, type Integrity, type Transfer } from './api';
import { formatMinor } from './money';

export default function AdminPanel() {
  const [currencies, setCurrencies] = useState<CurrencyItem[]>([]);
  const [defaultCurrency, setDefaultCurrency] = useState('');
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [transfers, setTransfers] = useState<Transfer[]>([]);
  const [integrity, setIntegrity] = useState<Integrity | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const catalogue = await api.getCurrencies();
      const [accountList, transferList, report] = await Promise.all([
        api.getAccounts(),
        api.getTransfers(),
        api.getIntegrity(),
      ]);
      const detailed = await Promise.all(
        transferList.map((summary) => api.getTransfer(summary.id)),
      );
      setCurrencies(catalogue.currencies);
      setDefaultCurrency(catalogue.defaultCurrency);
      setAccounts(accountList);
      setTransfers(detailed);
      setIntegrity(report);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not load admin data.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div className="app">
      <header className="topbar">
        <h1>ProofLedger Admin</h1>
        <div className="topbar-actions">
          <p className="badge-test-money">Test money only</p>
          <a href="/">Back to ledger</a>
        </div>
      </header>

      <p className="claim">
        Local read-only admin panel. Transfers and ledger entries are append-only. No login in
        this version.
      </p>

      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}

      <main className="grid">
        <section aria-labelledby="admin-integrity-heading" className="card">
          <h2 id="admin-integrity-heading">Integrity</h2>
          <button type="button" onClick={() => void load()} disabled={loading}>
            {loading ? 'Refreshing…' : 'Refresh data'}
          </button>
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
              <p>Accounts checked: {integrity.accountsChecked}</p>
              <p>Transfers checked: {integrity.transfersChecked}</p>
              <div className="table-scroll">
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
                    {integrity.totals.length === 0 && (
                      <tr>
                        <td colSpan={3}>No accounts yet.</td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </section>

        <section aria-labelledby="admin-currencies-heading" className="card">
          <h2 id="admin-currencies-heading">Currencies</h2>
          <p>Default currency: {defaultCurrency || 'Loading…'}</p>
          <div className="table-scroll">
            <table className="totals">
              <caption>Enabled currencies</caption>
              <thead>
                <tr>
                  <th scope="col">Currency</th>
                  <th scope="col">Decimals</th>
                </tr>
              </thead>
              <tbody>
                {currencies.map((currency) => (
                  <tr key={currency.code}>
                    <th scope="row">{currency.code}</th>
                    <td>{currency.decimals}</td>
                  </tr>
                ))}
                {currencies.length === 0 && (
                  <tr>
                    <td colSpan={2}>No enabled currencies loaded yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </section>

        <section aria-labelledby="admin-accounts-heading" className="card">
          <h2 id="admin-accounts-heading">Accounts</h2>
          <div className="table-scroll">
            <table className="totals">
              <caption>All accounts</caption>
              <thead>
                <tr>
                  <th scope="col">ID</th>
                  <th scope="col">Name</th>
                  <th scope="col">Currency</th>
                  <th scope="col">Opening balance</th>
                  <th scope="col">Balance</th>
                  <th scope="col">Version</th>
                  <th scope="col">Created at</th>
                </tr>
              </thead>
              <tbody>
                {accounts.map((account) => (
                  <tr key={account.id}>
                    <th scope="row">#{account.id}</th>
                    <td>{account.name}</td>
                    <td>{account.currency}</td>
                    <td>{formatMinor(account.openingBalanceMinor, account.currency)}</td>
                    <td>{formatMinor(account.balanceMinor, account.currency)}</td>
                    <td>{account.version}</td>
                    <td>
                      <time dateTime={account.createdAt}>{account.createdAt}</time>
                    </td>
                  </tr>
                ))}
                {accounts.length === 0 && (
                  <tr>
                    <td colSpan={7}>No accounts yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </section>

        <section aria-labelledby="admin-transfers-heading" className="card">
          <h2 id="admin-transfers-heading">Transfers</h2>
          <div className="table-scroll">
            <table className="totals">
              <caption>All transfers and ledger entries</caption>
              <thead>
                <tr>
                  <th scope="col">ID</th>
                  <th scope="col">Currency</th>
                  <th scope="col">Amount</th>
                  <th scope="col">Source</th>
                  <th scope="col">Destination</th>
                  <th scope="col">Created at</th>
                  <th scope="col">Entries</th>
                </tr>
              </thead>
              <tbody>
                {transfers.map((transfer) => (
                  <tr key={transfer.id}>
                    <th scope="row">#{transfer.id}</th>
                    <td>{transfer.currency}</td>
                    <td>{formatMinor(transfer.amountMinor, transfer.currency)}</td>
                    <td>#{transfer.sourceAccountId}</td>
                    <td>#{transfer.destinationAccountId}</td>
                    <td>
                      <time dateTime={transfer.createdAt}>{transfer.createdAt}</time>
                    </td>
                    <td>
                      <ul className="entries">
                        {transfer.postings.map((posting, index) => (
                          <li key={index}>
                            {posting.direction} account #{posting.accountId}{' '}
                            {formatMinor(posting.amountMinor, transfer.currency)}
                          </li>
                        ))}
                      </ul>
                    </td>
                  </tr>
                ))}
                {transfers.length === 0 && (
                  <tr>
                    <td colSpan={7}>No transfers yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </section>
      </main>
    </div>
  );
}
