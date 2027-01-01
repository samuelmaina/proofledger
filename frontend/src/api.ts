export interface CurrencyItem {
  code: string;
  decimals: number;
}

export interface CurrencyResponse {
  defaultCurrency: string;
  currencies: CurrencyItem[];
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

async function parseError(response: Response): Promise<Error> {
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
  return new Error(message);
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response;
  try {
    response = await fetch(path, init);
  } catch {
    throw new Error('Network error. Check that the app is running, then retry.');
  }
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as T;
}

export const api = {
  getCurrencies(): Promise<CurrencyResponse> {
    return request<CurrencyResponse>('/api/currencies');
  },

  getAccounts(): Promise<Account[]> {
    return request<Account[]>('/api/accounts');
  },

  createAccount(input: CreateAccountInput): Promise<Account> {
    return request<Account>('/api/accounts', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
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
        'Content-Type': 'application/json',
        'Idempotency-Key': idempotencyKey,
      },
      body: JSON.stringify(input),
    });
  },

  getIntegrity(): Promise<Integrity> {
    return request<Integrity>('/api/integrity');
  },
};
