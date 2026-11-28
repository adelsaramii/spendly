/**
 * Tracks the last time the client observed a successful network response.
 *
 * Stored in localStorage so it survives reloads and offline cold-boots, and
 * read by the OfflineBanner to show "Last synced at <time>" to the user.
 */
const KEY = 'spendly:lastSyncedAt';

export function readLastSyncedAt(): number | null {
  try {
    const raw = window.localStorage.getItem(KEY);
    if (!raw) return null;
    const parsed = Number.parseInt(raw, 10);
    return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
  } catch {
    return null;
  }
}

export function writeLastSyncedAt(timestamp: number = Date.now()): void {
  try {
    window.localStorage.setItem(KEY, String(timestamp));
  } catch {
    // intentionally ignore — storage may be disabled
  }
}

/** Format an epoch-ms timestamp as a short locale time string ("3:42 PM"). */
export function formatLastSynced(timestamp: number | null): string | null {
  if (timestamp === null) return null;
  try {
    return new Date(timestamp).toLocaleTimeString(undefined, {
      hour: 'numeric',
      minute: '2-digit',
    });
  } catch {
    return null;
  }
}
