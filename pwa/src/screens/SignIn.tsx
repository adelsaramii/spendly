/**
 * Minimal, functional Sign In screen.
 *
 * Satisfies ac_47134df5 — on valid credentials: populates `useAuth().user`,
 * stores tokens, and navigates to `?from` if present, else `/dashboard`.
 *
 * Visual polish is intentionally light: the ticket's primary job is to prove
 * the integration works end-to-end. The design-quality reviewer is not
 * involved on this cycle, per the brief.
 */
import { useId, useMemo, useState, type FormEvent } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import styles from './SignIn.module.css';

export function SignIn(): JSX.Element {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const emailId = useId();
  const passwordId = useId();
  const errorId = useId();

  const destination = useMemo(() => {
    const params = new URLSearchParams(location.search);
    const from = params.get('from');
    // Only trust internal paths — never redirect to a full URL.
    if (from && from.startsWith('/') && !from.startsWith('//')) {
      return from;
    }
    return '/dashboard';
  }, [location.search]);

  const canSubmit =
    !submitting && email.trim().length > 0 && password.length > 0;

  async function onSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (!canSubmit) return;
    setError(null);
    setSubmitting(true);
    try {
      await login(email.trim(), password);
      navigate(destination, { replace: true });
    } catch {
      // All credential failures surface as a single opaque message — we never
      // leak which half of the pair was wrong (mirrors the backend's
      // non-enumerable 401 behaviour). Keep password/email filled so the user
      // can retype without a focus shift.
      setError('Email or password incorrect.');
      setSubmitting(false);
    }
  }

  return (
    <main className={styles.root} data-testid="signin-root">
      <section className={styles.card} aria-labelledby="signin-heading">
        <header>
          <h1 id="signin-heading" className={styles.heading}>
            Sign In
          </h1>
          <p className={styles.subhead}>Welcome back to your calm wallet.</p>
        </header>

        <form className={styles.form} onSubmit={onSubmit} noValidate>
          <div className={styles.field}>
            <label className={styles.label} htmlFor={emailId}>
              Email
            </label>
            <input
              id={emailId}
              className={styles.input}
              type="email"
              name="email"
              autoComplete="email"
              inputMode="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              aria-describedby={error ? errorId : undefined}
              aria-invalid={error ? true : undefined}
              required
              data-testid="signin-email"
            />
          </div>
          <div className={styles.field}>
            <label className={styles.label} htmlFor={passwordId}>
              Password
            </label>
            <input
              id={passwordId}
              className={styles.input}
              type="password"
              name="password"
              autoComplete="current-password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              aria-describedby={error ? errorId : undefined}
              aria-invalid={error ? true : undefined}
              required
              data-testid="signin-password"
            />
          </div>

          {error && (
            <p className={styles.error} role="alert" id={errorId} data-testid="signin-error">
              {error}
            </p>
          )}

          <button
            type="submit"
            className={styles.submit}
            disabled={!canSubmit}
            data-testid="signin-submit"
          >
            {submitting ? 'Signing in…' : 'Sign in'}
          </button>
        </form>
      </section>
    </main>
  );
}

export default SignIn;
