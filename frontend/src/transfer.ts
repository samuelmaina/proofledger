import type { Account } from './api';

/** Destination accounts must be different from the source and share its currency. */
export function destinationOptions(accounts: Account[], sourceAccountId: number | null): Account[] {
  if (sourceAccountId === null) {
    return [];
  }
  const source = accounts.find((account) => account.id === sourceAccountId);
  if (!source) {
    return [];
  }
  return accounts.filter((account) => account.id !== source.id && account.currency === source.currency);
}

export interface TransferRequestShape {
  sourceAccountId: number;
  destinationAccountId: number;
  amountMinor: number;
}

function defaultKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `key-${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

/**
 * Keeps one Idempotency-Key per distinct transfer request.
 * A retry of the same request reuses the key; a changed request gets a new key.
 */
export class IdempotencyKeyStore {
  private signature: string | null = null;
  private key: string | null = null;

  constructor(private readonly generate: () => string = defaultKey) {}

  keyFor(request: TransferRequestShape): string {
    const nextSignature = JSON.stringify([
      request.sourceAccountId,
      request.destinationAccountId,
      request.amountMinor,
    ]);
    if (this.signature !== nextSignature || this.key === null) {
      this.signature = nextSignature;
      this.key = this.generate();
    }
    return this.key;
  }

  /** Mark the current attempt as finished so the next attempt gets a new key. */
  complete(): void {
    this.signature = null;
    this.key = null;
  }
}
