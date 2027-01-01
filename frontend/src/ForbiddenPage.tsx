import type { AuthUser } from './api';
import AppHeader, { Footer } from './AppHeader';

interface Props {
  session: AuthUser;
  onLogout: () => void;
}

export default function ForbiddenPage({ session, onLogout }: Props) {
  return (
    <div className="app">
      <AppHeader session={session} onLogout={onLogout} />
      <main className="card mx-auto max-w-xl p-6 text-center" aria-labelledby="forbidden-heading">
        <div className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-2xl bg-[var(--bad-bg)] text-[var(--bad-text)]">
          <svg viewBox="0 0 24 24" width="28" height="28" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
            <rect x="4" y="10" width="16" height="10" rx="2" />
            <path d="M8 10V7a4 4 0 0 1 8 0v3M12 14v2" />
          </svg>
        </div>
        <h2 id="forbidden-heading" className="text-2xl font-bold tracking-tight">
          Admin access required
        </h2>
        <p className="mt-2 opacity-75">
          Your account does not have the ADMIN role. Sign in with an admin account to open the
          read-only admin panel.
        </p>
        <div className="mt-5 flex flex-wrap justify-center gap-2">
          <a href="/" className="btn-primary inline-flex items-center justify-center">
            Back to ledger
          </a>
        </div>
      </main>
      <Footer />
    </div>
  );
}
