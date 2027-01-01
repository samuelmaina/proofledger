import { describe, expect, it } from 'vitest';
import { destinationOptions, IdempotencyKeyStore } from './transfer';
import type { Account } from './api';

const accounts: Account[] = [
  { id: 1, name: 'KES A', currency: 'KES', openingBalanceMinor: 1000, balanceMinor: 1000, version: 0, createdAt: '' },
  { id: 2, name: 'KES B', currency: 'KES', openingBalanceMinor: 0, balanceMinor: 0, version: 0, createdAt: '' },
  { id: 3, name: 'USD A', currency: 'USD', openingBalanceMinor: 0, balanceMinor: 0, version: 0, createdAt: '' },
];

describe('destinationOptions', () => {
  it('offers only other accounts in the same currency as the source', () => {
    expect(destinationOptions(accounts, 1).map((a) => a.id)).toEqual([2]);
    expect(destinationOptions(accounts, 3).map((a) => a.id)).toEqual([]);
    expect(destinationOptions(accounts, null)).toEqual([]);
  });
});

describe('IdempotencyKeyStore', () => {
  it('generates a key per attempt, reuses it for a retry, and renews it when the request changes', () => {
    let calls = 0;
    const store = new IdempotencyKeyStore(() => `key-${++calls}`);
    const request = { sourceAccountId: 1, destinationAccountId: 2, amountMinor: 1000 };
    expect(store.keyFor(request)).toBe('key-1');
    expect(store.keyFor(request)).toBe('key-1');
    expect(store.keyFor({ ...request, amountMinor: 2000 })).toBe('key-2');
  });

  it('does not reuse a key after a successful attempt', () => {
    let n = 0;
    const store = new IdempotencyKeyStore(() => `key-${++n}`);
    const request = { sourceAccountId: 1, destinationAccountId: 2, amountMinor: 1000 };
    expect(store.keyFor(request)).toBe('key-1');
    store.complete();
    expect(store.keyFor(request)).toBe('key-2');
    expect(store.keyFor(request)).toBe('key-2');
  });

  it('returns a fresh key after the request changed once', () => {
    let n = 0;
    const store = new IdempotencyKeyStore(() => `key-${++n}`);
    const first = { sourceAccountId: 1, destinationAccountId: 2, amountMinor: 1000 };
    expect(store.keyFor(first)).toBe('key-1');
    const changed = { ...first, destinationAccountId: 3 };
    expect(store.keyFor(changed)).toBe('key-2');
    expect(store.keyFor(changed)).toBe('key-2');
    expect(store.keyFor(first)).toBe('key-3');
  });
});
