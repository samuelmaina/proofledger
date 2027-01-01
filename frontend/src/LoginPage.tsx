import { useState } from 'react';
import { Footer, LogoMark } from './AppHeader';
import ThemeControls from './ThemeControls';

interface Props {
  onLogin: (username: string, password: string) => Promise<void>;
}

export default function LoginPage({ onLogin }: Props) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    const name = username.trim();
    if (!name || !password) {
      setError('Enter your username and password.');
      return;
    }
    setSubmitting(true);
    try {
      await onLogin(name, password);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not sign in.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="relative flex min-h-screen flex-col justify-center px-4 py-8 sm:px-6">
      <div className="absolute right-4 top-4 z-10 sm:right-6 sm:top-6">
        <ThemeControls />
      </div>

      <main className="mx-auto grid w-full max-w-5xl items-center gap-8 lg:grid-cols-[1.05fr_0.95fr]">
        <section className="fade-up px-1 sm:px-2">
          <div className="mb-5 flex items-center gap-3">
            <LogoMark />
            <h1 className="text-3xl font-black tracking-tight sm:text-4xl">ProofLedger</h1>
          </div>
          <p className="max-w-xl text-base leading-relaxed opacity-80 sm:text-lg">
            A test-money ledger that proves its own math. Sign in to create accounts,
            post same-currency transfers, and check the append-only ledger.
          </p>
          <div className="mt-5 flex flex-wrap items-center gap-2">
            <span className="badge-test-money">Test money only</span>
            <span className="claim-pill">Append-only ledger</span>
            <span className="claim-pill">JML-checked core math</span>
          </div>
        </section>

        <section className="login-card card mx-auto w-full max-w-md" aria-labelledby="login-heading">
          <h2 id="login-heading" className="text-xl font-bold tracking-tight">
            Sign in
          </h2>
          <p className="mt-1 text-sm opacity-70">Use a local test account for this demo.</p>
          <form className="mt-5 space-y-4" onSubmit={handleSubmit} noValidate>
            <div>
              <label className="label" htmlFor="login-username">
                Username
              </label>
              <input
                id="login-username"
                className="input"
                autoComplete="username"
                value={username}
                onChange={(event) => setUsername(event.target.value)}
                maxLength={40}
                required
              />
            </div>
            <div>
              <label className="label" htmlFor="login-password">
                Password
              </label>
              <input
                id="login-password"
                className="input"
                type="password"
                autoComplete="current-password"
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                maxLength={128}
                required
              />
            </div>
            {error && (
              <p className="alert" role="alert">
                {error}
              </p>
            )}
            <button type="submit" className="btn-primary w-full" disabled={submitting}>
              {submitting ? 'Signing in…' : 'Sign in'}
            </button>
          </form>
          <p className="mt-4 text-xs opacity-65">
            Default local accounts and environment overrides are listed in README.md.
          </p>
        </section>
      </main>

      <div className="mx-auto mt-10 w-full max-w-5xl">
        <Footer />
      </div>
    </div>
  );
}
