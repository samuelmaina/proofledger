import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import App from './App';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function installFetch(overrides: Record<string, unknown>) {
  const defaults: Record<string, unknown> = {
    '/api/v1/auth/me': {
      id: 1, username: 'admin', role: 'ADMIN', enabled: true, createdAt: '2027-01-01T00:00:00Z',
    },
    '/api/v1/currencies': {
      defaultCurrency: 'KES',
      currencies: [
        { code: 'KES', decimals: 2 },
        { code: 'USD', decimals: 2 },
      ],
    },
    '/api/v1/accounts': [],
    '/api/v1/transfers': [],
    '/api/v1/integrity': {
      ok: true,
      totals: [
        { currency: 'KES', totalOpeningBalanceMinor: 10000, totalBalanceMinor: 10000 },
        { currency: 'USD', totalOpeningBalanceMinor: 500, totalBalanceMinor: 500 },
      ],
      accountsChecked: 2,
      transfersChecked: 0,
      problems: [],
    },
  };
  const payloads = { ...defaults, ...overrides };
  const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
    const url = typeof input === 'string' ? input : input.toString();
    const path = url.split('?')[0];
    if (!(path in payloads)) {
      return jsonResponse({ title: 'Not found', status: 404 }, 404);
    }
    return jsonResponse(payloads[path]);
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

beforeEach(() => {
  localStorage.setItem('proofledger.auth.token', 'test-token');
});

afterEach(() => {
  vi.unstubAllGlobals();
  localStorage.clear();
});

describe('App', () => {
  it('shows a positive integrity badge and separate per-currency totals', async () => {
    installFetch({});
    render(<App />);

    expect(await screen.findByText('Integrity: OK')).toBeInTheDocument();
    expect(screen.getAllByText('KSh 100.00').length).toBeGreaterThan(0);
    expect(screen.getAllByText('$ 5.00').length).toBeGreaterThan(0);
    expect(screen.getByText('Test money only')).toBeInTheDocument();
    expect(screen.getByText(/Core balance math is checked with JML contracts and OpenJML/)).toBeInTheDocument();
  });

  it('shows a clear failure state with integrity problems', async () => {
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

    expect(await screen.findByText(/Integrity: FAILED/)).toBeInTheDocument();
    expect(screen.getByText('currency KES totals do not reconcile')).toBeInTheDocument();
  });

  it('does not reuse an Idempotency-Key when the same transfer is submitted again after success', async () => {
    const idempotencyKeys: string[] = [];
    let transferId = 0;
    const accounts = [
      { id: 1, name: 'Source', currency: 'KES', openingBalanceMinor: 10000, balanceMinor: 10000, version: 0, createdAt: '' },
      { id: 2, name: 'Dest', currency: 'KES', openingBalanceMinor: 0, balanceMinor: 0, version: 0, createdAt: '' },
    ];
    const transfers: Array<Record<string, unknown>> = [];
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = typeof input === 'string' ? input : input.toString();
      const path = url.split('?')[0];
      const method = init?.method ?? 'GET';
      if (path === '/api/v1/auth/me') {
        return jsonResponse({ id: 1, username: 'admin', role: 'ADMIN', enabled: true, createdAt: '2027-01-01T00:00:00Z' });
      }
      if (method === 'POST' && path === '/api/v1/transfers') {
        idempotencyKeys.push(String(new Headers(init?.headers).get('Idempotency-Key')));
        transferId += 1;
        const body = JSON.parse(String(init?.body)) as { sourceAccountId: number; destinationAccountId: number; amountMinor: number };
        const created = {
          id: transferId,
          sourceAccountId: body.sourceAccountId,
          destinationAccountId: body.destinationAccountId,
          currency: 'KES',
          amountMinor: body.amountMinor,
          createdAt: '2027-01-01T00:00:00Z',
          replayed: false,
          postings: [
            { accountId: body.destinationAccountId, direction: 'DEBIT', amountMinor: body.amountMinor },
            { accountId: body.sourceAccountId, direction: 'CREDIT', amountMinor: body.amountMinor },
          ],
        };
        transfers.push(created);
        return jsonResponse(created, 201);
      }
      if (path === '/api/v1/currencies') {
        return jsonResponse({ defaultCurrency: 'KES', currencies: [{ code: 'KES', decimals: 2 }, { code: 'USD', decimals: 2 }] });
      }
      if (path === '/api/v1/accounts') {
        return jsonResponse(accounts);
      }
      if (path === '/api/v1/transfers') {
        return jsonResponse(transfers.map((item) => {
          const { postings: _postings, replayed: _replayed, ...summary } = item;
          void _postings;
          void _replayed;
          return summary;
        }));
      }
      if (path.startsWith('/api/v1/transfers/')) {
        const id = Number(path.split('/').pop());
        return jsonResponse(transfers.find((item) => item.id === id));
      }
      if (path === '/api/v1/integrity') {
        return jsonResponse({ ok: true, totals: [], accountsChecked: 2, transfersChecked: transfers.length, problems: [] });
      }
      return jsonResponse({ title: 'Not found', status: 404 }, 404);
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<App />);
    const source = await screen.findByLabelText('Source account');
    await screen.findByRole('option', { name: /#1 Source/ });
    fireEvent.change(source, { target: { value: '1' } });
    fireEvent.change(screen.getByLabelText('Destination account (same currency)'), { target: { value: '2' } });
    fireEvent.change(screen.getByLabelText('Amount (major units)'), { target: { value: '10' } });
    fireEvent.click(screen.getByRole('button', { name: 'Post transfer' }));
    await waitFor(() => expect(idempotencyKeys).toHaveLength(1));

    fireEvent.change(screen.getByLabelText('Amount (major units)'), { target: { value: '10' } });
    fireEvent.click(screen.getByRole('button', { name: 'Post transfer' }));
    await waitFor(() => expect(idempotencyKeys).toHaveLength(2));
    expect(idempotencyKeys[0]).toBeTruthy();
    expect(idempotencyKeys[1]).toBeTruthy();
    expect(idempotencyKeys[0]).not.toBe(idempotencyKeys[1]);
  });

  it('defaults the account currency to the configured default and offers enabled currencies', async () => {
    installFetch({});
    render(<App />);

    const select = (await screen.findByLabelText('Currency')) as HTMLSelectElement;
    expect(select.value).toBe('KES');
    expect(Array.from(select.options).map((option) => option.value)).toEqual(['KES', 'USD']);
  });
});
