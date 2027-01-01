import { afterEach, describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import App from './App';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function installFetch(overrides: Record<string, unknown>) {
  const defaults: Record<string, unknown> = {
    '/api/currencies': {
      defaultCurrency: 'KES',
      currencies: [
        { code: 'KES', decimals: 2 },
        { code: 'USD', decimals: 2 },
      ],
    },
    '/api/accounts': [],
    '/api/transfers': [],
    '/api/integrity': {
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

afterEach(() => {
  vi.unstubAllGlobals();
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
      '/api/integrity': {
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

  it('defaults the account currency to the configured default and offers enabled currencies', async () => {
    installFetch({});
    render(<App />);

    const select = (await screen.findByLabelText('Currency')) as HTMLSelectElement;
    expect(select.value).toBe('KES');
    expect(Array.from(select.options).map((option) => option.value)).toEqual(['KES', 'USD']);
  });
});
