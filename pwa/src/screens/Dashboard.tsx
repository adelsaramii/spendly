/**
 * Dashboard — real (post-a11y-audit) implementation.
 *
 * Replaces DashboardStub with a minimal screen that exposes navigation to
 * Add Expense and Settings, so the keyboard-only navigation suite
 * (ac_ecbfba33) can drive the full Sign In → Dashboard → Add Expense →
 * Settings → Sign Out flow without any pointer input.
 *
 * Still stub-level visually — the real dashboard is a later ticket; this
 * ticket's remit is accessibility, not feature-complete content.
 */
import { useEffect } from 'react';
import { Link } from 'react-router-dom';
import { writeLastSyncedAt } from '../sync/lastSynced';
import styles from './Dashboard.module.css';

export function Dashboard(): JSX.Element {
  useEffect(() => {
    writeLastSyncedAt();
  }, []);

  return (
    <main
      className={styles.root}
      data-testid="dashboard-root"
      aria-labelledby="dashboard-heading"
    >
      <header className={styles.header}>
        <h1 id="dashboard-heading" className={styles.heading}>
          Dashboard
        </h1>
      </header>

      <nav className={styles.nav} aria-label="Primary">
        <Link
          to="/expenses/new"
          className={styles.navLink}
          data-testid="dashboard-add-expense"
        >
          Add expense
        </Link>
        <Link
          to="/settings"
          className={styles.navButton}
          data-testid="dashboard-settings"
        >
          Settings
        </Link>
      </nav>

      <p className={styles.hint}>
        Replaced by the Dashboard ticket. Links above are real routes so the
        keyboard-navigation audit can traverse the full user flow.
      </p>
    </main>
  );
}

export default Dashboard;
