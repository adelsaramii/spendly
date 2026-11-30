/**
 * Settings — minimal accessible screen.
 *
 * Added for task_whkrcpuz so the keyboard-navigation audit can reach a
 * screen that owns the Sign Out action. Final tab stop of the primary
 * flow is the Sign Out button, which clears the session and routes the
 * user back to /signin.
 */
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import styles from './Settings.module.css';

export function Settings(): JSX.Element {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  async function handleSignOut(): Promise<void> {
    await logout();
    navigate('/signin', { replace: true });
  }

  return (
    <main
      className={styles.root}
      data-testid="settings-root"
      aria-labelledby="settings-heading"
    >
      <section className={styles.card}>
        <h1 id="settings-heading" className={styles.heading}>
          Settings
        </h1>

        <section
          className={styles.section}
          aria-labelledby="settings-account-heading"
        >
          <h2 id="settings-account-heading" className={styles.sectionHeading}>
            Account
          </h2>
          <p className={styles.detail} data-testid="settings-account-email">
            Signed in as {user?.email ?? 'guest'}
          </p>
        </section>

        <div className={styles.actions}>
          <button
            type="button"
            className={styles.signOut}
            onClick={handleSignOut}
            data-testid="settings-signout"
          >
            Sign out
          </button>
          <Link
            to="/dashboard"
            className={styles.back}
            data-testid="settings-back"
          >
            Back to dashboard
          </Link>
        </div>
      </section>
    </main>
  );
}

export default Settings;
