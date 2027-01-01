import type { AuthUser } from './api';
import ThemeControls from './ThemeControls';

interface Props {
  session: AuthUser;
  onLogout: () => void;
  adminView?: boolean;
}

export function LogoMark() {
  return (
    <span className="logo-mark" aria-hidden="true">
      <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
        <path d="M4 6.5A2.5 2.5 0 0 1 6.5 4H20v15H6.5A2.5 2.5 0 0 0 4 21.5Z" />
        <path d="M4 6.5v15M8.5 8.5h7M8.5 12h5" />
      </svg>
    </span>
  );
}

export function Footer() {
  return (
    <footer className="footer mt-8 flex flex-wrap items-center justify-between gap-2 text-xs">
      <span>ProofLedger v{__APP_VERSION__} · test money only</span>
      <span>Append-only ledger · integer minor units</span>
    </footer>
  );
}

export default function AppHeader({ session, onLogout, adminView = false }: Props) {
  return (
    <header className="glass sticky top-3 z-20 mb-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl px-4 py-3">
      <div className="flex min-w-0 items-center gap-3">
        <a href="/" className="brand-link flex items-center gap-2.5">
          <LogoMark />
          <h1 className="truncate text-lg font-bold tracking-tight sm:text-xl">
            {adminView ? 'ProofLedger Admin' : 'ProofLedger'}
          </h1>
        </a>
        <span className="badge-test-money hidden sm:inline-flex">Test money only</span>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        <nav aria-label="Primary" className="flex items-center gap-1">
          {adminView ? (
            <a href="/" className="nav-link">
              Back to ledger
            </a>
          ) : session.role === 'ADMIN' ? (
            <a href="/admin" className="nav-link">
              Admin panel
            </a>
          ) : null}
        </nav>
        <ThemeControls />
        <span className="user-chip flex items-center gap-2" title={`${session.username} (${session.role})`}>
          <span className="user-avatar" aria-hidden="true">
            {session.username.slice(0, 1).toUpperCase()}
          </span>
          <span className="flex flex-col leading-tight">
            <span className="max-w-[9rem] truncate text-sm font-semibold">{session.username}</span>
            <span className="text-[0.65rem] font-bold uppercase tracking-wider opacity-75">{session.role}</span>
          </span>
        </span>
        <button type="button" className="btn-secondary compact" onClick={onLogout}>
          Log out
        </button>
      </div>
    </header>
  );
}
