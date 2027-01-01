import { afterEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import App from './App';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(body === null ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

const adminUser = {
  id: 1, username: 'admin', role: 'ADMIN', enabled: true, createdAt: '2027-01-01T00:00:00Z',
};
const demoUser = {
  id: 2, username: 'demo', role: 'USER', enabled: true, createdAt: '2027-01-01T00:00:01Z',
};

const defaultPayloads: Record<string, unknown> = {
  '/api/v1/currencies': {
    defaultCurrency: 'KES',
    currencies: [
      { code: 'KES', decimals: 2 },
      { code: 'USD', decimals: 2 },
    ],
  },
  '/api/v1/accounts': [],
  '/api/v1/transfers': [],
  '/api/v1/integrity': { ok: true, totals: [], accountsChecked: 0, transfersChecked: 0, problems: [] },
  '/api/v1/admin/users': [adminUser, demoUser],
};

function installFetch(options: {
  me?: unknown;
  meStatus?: number;
  loginStatus?: number;
  loginBody?: unknown;
} = {}) {
  const payloads = { ...defaultPayloads };
  if (options.me !== undefined) payloads['/api/v1/auth/me'] = options.me;
  const calls: Array<{ path: string; method: string; auth: string | null }> = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = typeof input === 'string' ? input : input.toString();
    const path = url.split('?')[0];
    const method = init?.method ?? 'GET';
    const headers = new Headers(init?.headers);
    calls.push({ path, method, auth: headers.get('Authorization') });
    if (method === 'POST' && path === '/api/v1/auth/login') {
      if ((options.loginStatus ?? 200) !== 200) {
        return jsonResponse({ status: 401, title: 'Unauthorized', detail: 'invalid username or password' }, 401);
      }
      return jsonResponse(
        options.loginBody ?? {
          token: 'fresh-jwt',
          tokenType: 'Bearer',
          expiresAt: '2027-01-01T22:00:00Z',
          user: adminUser,
        },
      );
    }
    if (method === 'POST' && path === '/api/v1/auth/logout') {
      return jsonResponse(null, 204);
    }
    if (path === '/api/v1/auth/me') {
      if ((options.meStatus ?? 200) !== 200 || options.me === undefined) {
        return jsonResponse({ status: 401, title: 'Unauthorized', detail: 'invalid or expired token' }, 401);
      }
      return jsonResponse(options.me);
    }
    if (!(path in payloads)) {
      return jsonResponse({ title: 'Not found', status: 404 }, 404);
    }
    return jsonResponse(payloads[path]);
  });
  vi.stubGlobal('fetch', fetchMock);
  return { calls, fetchMock };
}

afterEach(() => {
  vi.unstubAllGlobals();
  localStorage.clear();
  window.history.pushState({}, '', '/');
});

describe('Authentication and authorization UI', () => {
  it('shows the login screen when no token is stored and does not call the ledger API', async () => {
    const { fetchMock } = installFetch({ me: adminUser });
    render(<App />);
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument();
    expect(screen.getByLabelText('Username')).toBeInTheDocument();
    expect(screen.getByLabelText('Password')).toBeInTheDocument();
    expect(screen.getByText('Test money only')).toBeInTheDocument();
    expect(screen.getAllByText(/v0\.2\.0/).length).toBeGreaterThan(0);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('signs in, stores the JWT, and sends it as a bearer token on ledger calls', async () => {
    const { calls } = installFetch({
      loginBody: { token: 'fresh-jwt', tokenType: 'Bearer', expiresAt: '2027-01-01T22:00:00Z', user: adminUser },
    });
    render(<App />);
    fireEvent.change(screen.getByLabelText('Username'), { target: { value: 'admin' } });
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'proofledger-admin' } });
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByText('Integrity: OK')).toBeInTheDocument();
    expect(localStorage.getItem('proofledger.auth.token')).toBe('fresh-jwt');
    expect(screen.getByText('admin')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Admin panel' })).toHaveAttribute('href', '/admin');
    const ledgerCalls = calls.filter((call) => call.path === '/api/v1/accounts');
    expect(ledgerCalls.length).toBeGreaterThan(0);
    expect(ledgerCalls.every((call) => call.auth === 'Bearer fresh-jwt')).toBe(true);
  });

  it('shows the server login error and stays on the login screen', async () => {
    installFetch({ loginStatus: 401 });
    render(<App />);
    fireEvent.change(screen.getByLabelText('Username'), { target: { value: 'admin' } });
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'wrong-password' } });
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('invalid username or password');
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeInTheDocument();
    expect(localStorage.getItem('proofledger.auth.token')).toBeNull();
  });

  it('clears an invalid stored token and shows the login screen', async () => {
    localStorage.setItem('proofledger.auth.token', 'expired-jwt');
    const { calls } = installFetch({ meStatus: 401 });
    render(<App />);
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument();
    expect(localStorage.getItem('proofledger.auth.token')).toBeNull();
    const meCall = calls.find((call) => call.path === '/api/v1/auth/me');
    expect(meCall?.auth).toBe('Bearer expired-jwt');
  });

  it('shows a forbidden view and hides the admin link for a regular USER at /admin', async () => {
    localStorage.setItem('proofledger.auth.token', 'user-jwt');
    window.history.pushState({}, '', '/admin');
    const { calls } = installFetch({ me: demoUser });
    render(<App />);

    expect(await screen.findByRole('heading', { name: 'Admin access required' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Admin panel' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Back to ledger' })).toHaveAttribute('href', '/');
    expect(calls.some((call) => call.path === '/api/v1/admin/users')).toBe(false);
    expect(screen.getByText('demo')).toBeInTheDocument();
    expect(screen.getByText('USER')).toBeInTheDocument();
  });

  it('logs out, revokes the token on the server, and returns to the login screen', async () => {
    localStorage.setItem('proofledger.auth.token', 'admin-jwt');
    const { calls } = installFetch({ me: adminUser });
    render(<App />);
    await screen.findByText('Integrity: OK');
    fireEvent.click(screen.getByRole('button', { name: 'Log out' }));

    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument();
    expect(localStorage.getItem('proofledger.auth.token')).toBeNull();
    const logout = calls.find((call) => call.path === '/api/v1/auth/logout');
    expect(logout?.method).toBe('POST');
    expect(logout?.auth).toBe('Bearer admin-jwt');
  });

  it('shows the admin panel with local users for an ADMIN at /admin', async () => {
    localStorage.setItem('proofledger.auth.token', 'admin-jwt');
    window.history.pushState({}, '', '/admin');
    installFetch({ me: adminUser });
    render(<App />);

    expect(await screen.findByRole('heading', { name: 'ProofLedger Admin' })).toBeInTheDocument();
    expect(await screen.findByRole('table', { name: 'Local users' })).toBeInTheDocument();
    expect(screen.getByText('demo')).toBeInTheDocument();
    expect(screen.getByText('USER')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByText('Integrity: OK')).toBeInTheDocument());
  });
});
