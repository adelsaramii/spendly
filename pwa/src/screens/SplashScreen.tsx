import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { REFRESH_TOKEN_STORAGE_KEY } from '../auth/AuthContext';
import styles from './SplashScreen.module.css';

// Splash hydrates on refresh-token presence only. Access tokens are never
// persisted to localStorage (CWE-79 defence); AuthProvider exchanges the
// refresh token for a fresh pair at mount time. Presence here is a routing
// hint — "route into the authenticated area, let AuthProvider do the work".
function hasStoredRefreshToken(): boolean {
  try {
    return window.localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY) !== null;
  } catch {
    return false;
  }
}

type SplashState = 'default' | 'loading' | 'error';

const SPINNER_DELAY_MS = 400;

function prefersReducedMotion(): boolean {
  if (typeof window === 'undefined' || !window.matchMedia) return false;
  return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

export function SplashScreen(): JSX.Element {
  const navigate = useNavigate();
  const [state, setState] = useState<SplashState>('default');
  const [spinnerVisible, setSpinnerVisible] = useState<boolean>(prefersReducedMotion());
  const attemptRef = useRef(0);

  useEffect(() => {
    const reducedMotion = prefersReducedMotion();
    const started = Date.now();

    // Reveal the hairline spinner after 400ms unless reduced-motion is on.
    let spinnerTimer: ReturnType<typeof setTimeout> | null = null;
    if (!reducedMotion) {
      spinnerTimer = setTimeout(() => {
        setSpinnerVisible(true);
      }, SPINNER_DELAY_MS);
    }

    // Probe auth. localStorage is synchronous, but we keep a minimum
    // 400ms display so the splash doesn't flash. Reduced-motion skips the wait.
    const destination = hasStoredRefreshToken() ? '/dashboard' : '/signin';
    const elapsed = Date.now() - started;
    const wait = reducedMotion ? 0 : Math.max(0, SPINNER_DELAY_MS - elapsed);

    const navTimer = setTimeout(() => {
      try {
        navigate(destination, { replace: true });
      } catch {
        setState('error');
        setSpinnerVisible(false);
      }
    }, wait);

    return () => {
      if (spinnerTimer) clearTimeout(spinnerTimer);
      clearTimeout(navTimer);
    };
    // Re-run when the user clicks "Try again" (attemptRef is read via dependency).
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [attemptRef.current, navigate]);

  const handleRetry = (): void => {
    attemptRef.current += 1;
    setState('default');
    setSpinnerVisible(prefersReducedMotion());
  };

  const isBusy = state !== 'error';

  return (
    <main
      className={styles.root}
      aria-busy={isBusy}
      data-state={state}
      data-testid="splash-root"
    >
      <div className={styles.stack}>
        <h1 className={styles.wordmark} aria-label="Spendly">
          Spendly
        </h1>

        {state !== 'error' && (
          <div
            className={`${styles.spinner} ${spinnerVisible ? styles.spinnerVisible : ''}`}
            role="status"
            aria-hidden={!spinnerVisible}
            data-testid="splash-spinner"
          >
            <span className="sr-only">Loading</span>
          </div>
        )}

        {state === 'error' && (
          <div className={styles.errorBlock} role="alert">
            <p className={styles.errorText}>
              Couldn&apos;t reach your account. Check your connection and try again.
            </p>
            <button
              type="button"
              className={styles.retryButton}
              onClick={handleRetry}
              autoFocus
            >
              Try again
            </button>
          </div>
        )}
      </div>
    </main>
  );
}

export default SplashScreen;
