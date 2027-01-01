import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import App from './App';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

const accountOne = {
  id: 1,
  name: 'Ada Wallet',
  currency: 'KES',
  openingBalanceMinor: 10000,
  balanceMinor: 7500,
  version: 0,
  createdAt: '2027-01-01T00:00:00Z',
};

const accountTwo = {
  id: 2,
  name: 'Dollar Wallet',
  currency: 'USD',
  openingBalanceMinor: 500,
  balanceMinor: 500,
  version: 0,
  createdAt: '2027-01-01T00:00:01Z',
};

const accountThree = {
  id: 3,
  name: 'Bob Wallet',
  currency: 'KES',
  openingBalanceMinor: 0,
  balanceMinor: 2500,
  version: 0,
  createdAt: '2027-01-01T00:00:02Z',
};

const transferDetail = {
  id: 1,
  sourceAccountId: 1,
  destinationAccountId: 3,
  currency: 'KES',
  amountMinor: 2500,
  createdAt: '2027-01-01T00:00:03Z',
  replayed: false,
  postings: [
    { accountId: 3, direction: 'DEBIT', amountMinor: 2500 },
    { accountId: 1, direction: 'CREDIT', amountMinor: 2500 },
  ],
};

function installFetch(overrides: Record<string, unknown> = {}) {
  const payloads: Record<string, unknown> = {
    '/api/v1/auth/me': {
      id: 1, username: 'admin', role: 'ADMIN', enabled: true, createdAt: '2027-01-01T00:00:00Z',
    },
    '/api/v1/admin/users': [
      { id: 1, username: 'admin', role: 'ADMIN', enabled: true, createdAt: '2027-01-01T00:00:00Z' },
      { id: 2, username: 'demo', role: 'USER', enabled: true, createdAt: '2027-01-01T00:00:01Z' },
    ],
    '/api/v1/currencies': {
      defaultCurrency: 'KES',
      currencies: [
        { code: 'KES', decimals: 2 },
        { code: 'USD', decimals: 2 },
      ],
    },
    '/api/v1/accounts': [accountOne, accountTwo, accountThree],
    '/api/v1/transfers': [
      {
        id: 1,
        sourceAccountId: 1,
        destinationAccountId: 3,
        currency: 'KES',
        amountMinor: 2500,
        createdAt: '2027-01-01T00:00:03Z',
      },
    ],
    '/api/v1/transfers/1': transferDetail,
    '/api/v1/integrity': {
      ok: true,
      totals: [
        { currency: 'KES', totalOpeningBalanceMinor: 10000, totalBalanceMinor: 10000 },
        { currency: 'USD', totalOpeningBalanceMinor: 500, totalBalanceMinor: 500 },
      ],
      accountsChecked: 3,
      transfersChecked: 1,
      problems: [],
    },
    ...overrides,
  };
  const calls: Array<{ path: string; method: string }> = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = typeof input === 'string' ? input : input.toString();
    const path = url.split('?')[0];
    calls.push({ path, method: init?.method ?? 'GET' });
    if (!(path in payloads)) {
      return jsonResponse({ title: 'Not found', status: 404 }, 404);
    }
    return jsonResponse(payloads[path]);
  });
  vi.stubGlobal('fetch', fetchMock);
  return { calls, fetchMock };
}

beforeEach(() => {
  localStorage.setItem('proofledger.auth.token', 'test-token');
});

afterEach(() => {
  vi.unstubAllGlobals();
  localStorage.clear();
  window.history.pushState({}, '', '/');
});

describe('AdminPanel', () => {
  it('renders the read-only admin panel at /admin with integrity, currencies, accounts, and entries', async () => {
    window.history.pushState({}, '', '/admin');
    const { calls } = installFetch();
    render(<App />);

    expect(await screen.findByRole('heading', { name: 'ProofLedger Admin' })).toBeInTheDocument();
    expect(screen.getByText('Test money only')).toBeInTheDocument();
    expect(screen.getByText(/Local read-only admin panel/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Back to ledger' })).toHaveAttribute('href', '/');
    expect(await screen.findByText('Integrity: OK')).toBeInTheDocument();

    expect(screen.getAllByText('KSh 100.00').length).toBeGreaterThan(0);
    expect(screen.getAllByText('$ 5.00').length).toBeGreaterThan(0);
    expect(screen.getByText('Default currency: KES')).toBeInTheDocument();
    expect(screen.getByRole('table', { name: 'Enabled currencies' })).toBeInTheDocument();
    expect(screen.getByRole('table', { name: 'All accounts' })).toBeInTheDocument();
    expect(screen.getByText('Ada Wallet')).toBeInTheDocument();
    expect(screen.getByText('KSh 75.00')).toBeInTheDocument();
    expect(screen.getAllByText('2027-01-01T00:00:00Z').length).toBeGreaterThan(0);
    expect(screen.getByRole('table', { name: 'All transfers and ledger entries' })).toBeInTheDocument();
    expect(screen.getByText('DEBIT account #3 KSh 25.00')).toBeInTheDocument();
    expect(screen.getByText('CREDIT account #1 KSh 25.00')).toBeInTheDocument();

    expect(screen.queryByRole('form')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Refresh data' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Log out' })).toBeInTheDocument();
    expect(screen.getByRole('table', { name: 'Local users' })).toBeInTheDocument();
    expect(screen.getByText('demo')).toBeInTheDocument();
    expect(calls.length).toBeGreaterThan(0);
    expect(calls.every((call) => call.method === 'GET')).toBe(true);
    expect(calls.every((call) => !call.path.includes('proof'))).toBe(true);
  });

  it('shows a clear failure state with integrity problems as text', async () => {
    window.history.pushState({}, '', '/admin');
    installFetch({
      '/api/v1/integrity': {
        ok: false,
        totals: [{ currency: 'KES', totalOpeningBalanceMinor: 10000, totalBalanceMinor: 9000 }],
        accountsChecked: 1,
        transfersChecked: 1,
        problems: ['currency KES totals do not reconcile'],
      },
    });
    render(<App />);

    expect(await screen.findByText('Integrity: FAILED (1 problem)')).toBeInTheDocument();
    expect(screen.getByText('currency KES totals do not reconcile')).toBeInTheDocument();
  });

  it('refreshes with a read-only GET when the refresh button is clicked', async () => {
    window.history.pushState({}, '', '/admin');
    const { calls } = installFetch();
    render(<App />);
    await screen.findByText('Integrity: OK');
    const before = calls.filter((call) => call.path === '/api/v1/integrity').length;

    fireEvent.click(screen.getByRole('button', { name: 'Refresh data' }));

    await waitFor(() => {
      const after = calls.filter((call) => call.path === '/api/v1/integrity').length;
      expect(after).toBe(before + 1);
    });
    expect(calls.every((call) => call.method === 'GET')).toBe(true);
  });

  it('links from the ledger page to the admin panel', async () => {
    installFetch();
    render(<App />);
    await screen.findByRole('heading', { name: 'ProofLedger' });
    expect(screen.getByRole('link', { name: 'Admin panel' })).toHaveAttribute('href', '/admin');
  });
});
