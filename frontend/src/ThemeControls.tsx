import { useEffect, useState } from 'react';
import {
  applyTheme,
  persistTheme,
  readStoredAccent,
  readStoredTheme,
  type Accent,
  type ThemeMode,
} from './theme';

const ACCENTS: Array<{ id: Accent; label: string; dot: string }> = [
  { id: 'indigo', label: 'Use indigo accent', dot: '#6366f1' },
  { id: 'emerald', label: 'Use emerald accent', dot: '#10b981' },
  { id: 'amber', label: 'Use amber accent', dot: '#f59e0b' },
];

export default function ThemeControls() {
  const [theme, setTheme] = useState<ThemeMode>(() => readStoredTheme());
  const [accent, setAccent] = useState<Accent>(() => readStoredAccent());

  useEffect(() => {
    applyTheme(theme, accent);
    persistTheme(theme, accent);
  }, [theme, accent]);

  const nextTheme: ThemeMode = theme === 'dark' ? 'light' : 'dark';

  return (
    <div className="theme-controls flex items-center gap-1.5" role="group" aria-label="Theme controls">
      <button
        type="button"
        className="icon-button"
        aria-label={`Switch to ${nextTheme} theme`}
        title={`Switch to ${nextTheme} theme`}
        onClick={() => setTheme(nextTheme)}
      >
        {theme === 'dark' ? (
          <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
            <circle cx="12" cy="12" r="4" />
            <path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" />
          </svg>
        ) : (
          <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M21 12.8A8.5 8.5 0 1 1 11.2 3a6.5 6.5 0 0 0 9.8 9.8Z" />
          </svg>
        )}
      </button>
      <span className="accent-dots flex items-center gap-1" aria-label="Accent choices">
        {ACCENTS.map((item) => (
          <button
            key={item.id}
            type="button"
            className={`accent-dot ${accent === item.id ? 'accent-dot-active' : ''}`}
            aria-label={item.label}
            aria-pressed={accent === item.id}
            title={item.label}
            style={{ backgroundColor: item.dot }}
            onClick={() => setAccent(item.id)}
          />
        ))}
      </span>
    </div>
  );
}
