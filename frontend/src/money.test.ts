import { describe, expect, it } from 'vitest';
import { formatMinor, parseMajorToMinor } from './money';

describe('parseMajorToMinor', () => {
  it('parses whole and 1-2 decimal major units exactly', () => {
    expect(parseMajorToMinor('25')).toBe(2500);
    expect(parseMajorToMinor('25.5')).toBe(2550);
    expect(parseMajorToMinor('25.50')).toBe(2550);
    expect(parseMajorToMinor('2.25')).toBe(225);
    expect(parseMajorToMinor('0')).toBe(0);
    expect(parseMajorToMinor('0.01')).toBe(1);
    expect(parseMajorToMinor('10000000000')).toBe(1_000_000_000_000);
  });

  it('rejects empty, signed, non-numeric, 3-decimal, and too-large input instead of rounding', () => {
    for (const bad of ['', ' ', 'abc', '-1', '+1', '1.234', '1.', '.5', '1,00', '1e2', ' 1.2.3 ']) {
      expect(parseMajorToMinor(bad), bad).toBeNull();
    }
    expect(parseMajorToMinor('10000000000.01')).toBeNull();
    expect(parseMajorToMinor('12345678901234')).toBeNull();
  });
});

describe('formatMinor', () => {
  it('formats exactly 2 decimals with KSh, $, and ISO code for other currencies', () => {
    expect(formatMinor(2500, 'KES')).toBe('KSh 25.00');
    expect(formatMinor(5, 'USD')).toBe('$ 0.05');
    expect(formatMinor(225, 'EUR')).toBe('EUR 2.25');
    expect(formatMinor(0, 'KES')).toBe('KSh 0.00');
  });
});
