export interface CurrencyItem {
  code: string;
  decimals: number;
}

export interface CurrencyResponse {
  defaultCurrency: string;
  currencies: CurrencyItem[];
}

export interface AuthUser {
  id: number;
  username: string;
  role: 'ADMIN' | 'USER';
  enabled: boolean;
  createdAt: string;
}

export interface LoginResponse {
  token: string;
  tokenType: string;
  expiresAt: string;
  user: AuthUser;
}

export interface Account {
  id: number;
  name: string;
  currency: string;
  openingBalanceMinor: number;
  balanceMinor: number;
  version: number;
  createdAt: string;
}

export interface CreateAccountInput {
  name: string;
  currency: string;
  openingBalanceMinor: number;
}

export interface CreateUserInput {
  username: string;
  password: string;
  role: 'ADMIN' | 'USER';
}

export interface VersionResponse {
  version: string;
}

export interface Posting {
  accountId: number;
  direction: 'DEBIT' | 'CREDIT';
  amountMinor: number;
}

export interface Transfer {
  id: number;
  sourceAccountId: number;
  destinationAccountId: number;
  currency: string;
  amountMinor: number;
  createdAt: string;
  replayed: boolean;
  postings: Posting[];
}

export interface TransferSummary {
  id: number;
  sourceAccountId: number;
  destinationAccountId: number;
  currency: string;
  amountMinor: number;
  createdAt: string;
}

export interface CurrencyTotal {
  currency: string;
  totalOpeningBalanceMinor: number;
  totalBalanceMinor: number;
}

export interface Integrity {
  ok: boolean;
  totals: CurrencyTotal[];
  accountsChecked: number;
  transfersChecked: number;
  problems: string[];
}

export interface CreateTransferInput {
  sourceAccountId: number;
  destinationAccountId: number;
  amountMinor: number;
}

export const TOKEN_KEY = 'proofledger.auth.token';

export function getStoredToken(): string | null {
  try {
    return window.localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

export function setStoredToken(token: string | null): void {
  try {
    if (token === null) {
      window.localStorage.removeItem(TOKEN_KEY);
    } else {
      window.localStorage.setItem(TOKEN_KEY, token);
    }
  } catch {
    // Browser storage can be blocked. The in-memory session still works for this tab.
  }
}

export class ApiError extends Error {
  status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

async function parseError(response: Response): Promise<ApiError> {
  let message = `Request failed with status ${response.status}`;
  try {
    const body = (await response.json()) as { detail?: string; title?: string };
    if (body.detail) {
      message = body.detail;
    } else if (body.title) {
      message = body.title;
    }
  } catch {
    // keep the status message
  }
  return new ApiError(message, response.status);
}

async function request<T>(path: string, init?: RequestInit, sendToken = true): Promise<T> {
  let response: Response;
  const headers = new Headers(init?.headers);
  if (init?.body !== undefined) {
    headers.set('Content-Type', 'application/json');
  }
  const token = getStoredToken();
  if (sendToken && token) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  try {
    response = await fetch(path, { ...init, headers });
  } catch {
    throw new ApiError('Network error. Check that the app is running, then retry.', 0);
  }
  if (!response.ok) {
    const error = await parseError(response);
    if (response.status === 401 && sendToken && token) {
      window.dispatchEvent(new Event('proofledger:unauthorized'));
    }
    throw error;
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export const api = {
  login(username: string, password: string): Promise<LoginResponse> {
    return request<LoginResponse>(
      '/api/auth/login',
      { method: 'POST', body: JSON.stringify({ username, password }) },
      false,
    );
  },

  me(): Promise<AuthUser> {
    return request<AuthUser>('/api/auth/me');
  },

  logout(): Promise<void> {
    return request<void>('/api/auth/logout', { method: 'POST' });
  },

  getAdminUsers(): Promise<AuthUser[]> {
    return request<AuthUser[]>('/api/admin/users');
  },

  createUser(input: CreateUserInput): Promise<AuthUser> {
    return request<AuthUser>('/api/admin/users', {
      method: 'POST',
      body: JSON.stringify(input),
    });
  },

  getVersion(): Promise<VersionResponse> {
    return request<VersionResponse>('/api/version', undefined, false);
  },

  getCurrencies(): Promise<CurrencyResponse> {
    return request<CurrencyResponse>('/api/currencies');
  },

  getAccounts(): Promise<Account[]> {
    return request<Account[]>('/api/accounts');
  },

  createAccount(input: CreateAccountInput): Promise<Account> {
    return request<Account>('/api/accounts', {
      method: 'POST',
      body: JSON.stringify(input),
    });
  },

  getTransfers(): Promise<TransferSummary[]> {
    return request<TransferSummary[]>('/api/transfers');
  },

  getTransfer(id: number): Promise<Transfer> {
    return request<Transfer>(`/api/transfers/${id}`);
  },

  createTransfer(idempotencyKey: string, input: CreateTransferInput): Promise<Transfer> {
    return request<Transfer>('/api/transfers', {
      method: 'POST',
      headers: {
        'Idempotency-Key': idempotencyKey,
      },
      body: JSON.stringify(input),
    });
  },

  getIntegrity(): Promise<Integrity> {
    return request<Integrity>('/api/integrity');
  },
};
