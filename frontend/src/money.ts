export const MAX_MINOR = 1_000_000_000_000;

/**
 * Parse major-unit text to integer minor units without floating point.
 * Accepts non-negative whole numbers and at most 2 decimal places.
 * Returns null for empty, signed, non-numeric, 3-decimal, or too-large input.
 */
export function parseMajorToMinor(input: string): number | null {
  const trimmed = input.trim();
  if (!/^\d+(\.\d{1,2})?$/.test(trimmed)) {
    return null;
  }
  const [whole, fraction = ''] = trimmed.split('.');
  if (whole.length > 12) {
    return null;
  }
  const wholeMinor = Number(whole) * 100;
  const fractionMinor = Number(fraction.padEnd(2, '0'));
  const minor = wholeMinor + fractionMinor;
  if (!Number.isSafeInteger(minor) || minor > MAX_MINOR) {
    return null;
  }
  return minor;
}

/** Format integer minor units with exactly 2 decimal places. */
export function formatMinor(minor: number, currency: string): string {
  const sign = minor < 0 ? '-' : '';
  const abs = Math.abs(minor);
  const whole = Math.floor(abs / 100);
  const fraction = String(abs % 100).padStart(2, '0');
  const amount = `${sign}${whole}.${fraction}`;
  if (currency === 'KES') {
    return `KSh ${amount}`;
  }
  if (currency === 'USD') {
    return `$ ${amount}`;
  }
  return `${currency} ${amount}`;
}
