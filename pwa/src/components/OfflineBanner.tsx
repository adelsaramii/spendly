import { useEffect, useState } from 'react';
import { formatLastSynced, readLastSyncedAt } from '../sync/lastSynced';
import styles from './OfflineBanner.module.css';

/**
 * Persistent banner shown at the top of the app when the browser reports
 * that it is offline. Also shows a "Last synced at <time>" hint pulled from
 * localStorage so the user knows how fresh the cached data is.
 *
 * Accessibility:
 *   - role="status" + aria-live="polite" so screen readers announce the
 *     connection loss without interrupting the current reading task.
 *   - data-testid="offline-banner" for deterministic E2E selection.
 */
function getInitialOnline(): boolean {
  if (typeof navigator === 'undefined') return true;
  // navigator.onLine defaults to true on first boot in jsdom.
  return navigator.onLine;
}

export function OfflineBanner(): JSX.Element | null {
  const [isOnline, setIsOnline] = useState<boolean>(getInitialOnline);
  const [lastSynced, setLastSynced] = useState<number | null>(() => readLastSyncedAt());

  useEffect(() => {
    const handleOnline = (): void => {
      setIsOnline(true);
      // Reading lastSyncedAt here lets other modules (e.g. the API client)
      // write the timestamp and have the banner pick it up on next transition.
      setLastSynced(readLastSyncedAt());
    };
    const handleOffline = (): void => {
      setIsOnline(false);
      setLastSynced(readLastSyncedAt());
    };

    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);

    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
  }, []);

  if (isOnline) {
    return null;
  }

  const formatted = formatLastSynced(lastSynced);

  return (
    <div
      className={styles.banner}
      role="status"
      aria-live="polite"
      data-testid="offline-banner"
    >
      <span className={styles.icon} aria-hidden="true">
        {/* Warning triangle — brown-brand compatible, currentColor. */}
        <svg viewBox="0 0 20 20" fill="none" xmlns="http://www.w3.org/2000/svg">
          <path
            d="M10 2.5L18.5 17H1.5L10 2.5Z"
            stroke="currentColor"
            strokeWidth="1.5"
            strokeLinejoin="round"
          />
          <path
            d="M10 8V11.5"
            stroke="currentColor"
            strokeWidth="1.5"
            strokeLinecap="round"
          />
          <circle cx="10" cy="14" r="0.9" fill="currentColor" />
        </svg>
      </span>
      <p className={styles.text}>You&apos;re offline. Showing cached data.</p>
      {formatted && (
        <span className={styles.timestamp} data-testid="offline-last-synced">
          Last synced at {formatted}
        </span>
      )}
    </div>
  );
}

export default OfflineBanner;
