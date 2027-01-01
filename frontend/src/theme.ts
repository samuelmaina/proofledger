export type ThemeMode = 'light' | 'dark';
export type Accent = 'indigo' | 'emerald' | 'amber';

export const THEME_KEY = 'proofledger.theme';
export const ACCENT_KEY = 'proofledger.accent';
export const APP_VERSION = __APP_VERSION__;

export function readStoredTheme(): ThemeMode {
  try {
    const saved = window.localStorage.getItem(THEME_KEY);
    if (saved === 'light' || saved === 'dark') {
      return saved;
    }
  } catch {
    // fall through to the system preference
  }
  const prefersDark = window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false;
  return prefersDark ? 'dark' : 'light';
}

export function readStoredAccent(): Accent {
  try {
    const saved = window.localStorage.getItem(ACCENT_KEY);
    if (saved === 'indigo' || saved === 'emerald' || saved === 'amber') {
      return saved;
    }
  } catch {
    // fall through to the default accent
  }
  return 'indigo';
}

export function applyTheme(theme: ThemeMode, accent: Accent): void {
  document.documentElement.dataset.theme = theme;
  document.documentElement.dataset.accent = accent;
}

export function persistTheme(theme: ThemeMode, accent: Accent): void {
  try {
    window.localStorage.setItem(THEME_KEY, theme);
    window.localStorage.setItem(ACCENT_KEY, accent);
  } catch {
    // Storage can be blocked. Theme still applies for this page load.
  }
}

export function applyInitialTheme(): void {
  applyTheme(readStoredTheme(), readStoredAccent());
}
