/**
 * Thin wrapper around the browser's localStorage auth slot.
 * A later ticket will replace this with a real auth-probe call.
 */
const KEY = 'spendly:auth';
const LAST_SYNCED_KEY = 'spendly:lastSyncedAt';
const API_CACHE_NAME = 'spendly-api-get';

export function readAuthToken(): string | null {
  try {
    return window.localStorage.getItem(KEY);
  } catch {
    return null;
  }
}

export function writeAuthToken(token: string): void {
  try {
    window.localStorage.setItem(KEY, token);
  } catch {
    // intentionally ignore — storage may be disabled
  }
}

/**
 * Evicts the Service Worker's `spendly-api-get` NetworkFirst bucket and the
 * "last synced" hint. Must run on every logout path — otherwise the next user
 * of a shared device can read the previous user's cached /api/ responses
 * (expenses/categories/budgets) via DevTools or by going offline (CWE-525 /
 * CWE-200). Safe no-op when cacheStorage is unavailable (SSR, old browsers).
 */
export async function clearAuthCaches(): Promise<void> {
  if (typeof caches !== 'undefined') {
    try {
      await caches.delete(API_CACHE_NAME);
    } catch {
      // storage disabled / SW not registered — no cached data to leak either
    }
  }
  try {
    window.localStorage.removeItem(LAST_SYNCED_KEY);
  } catch {
    // intentionally ignore
  }
}

export async function clearAuthToken(): Promise<void> {
  try {
    window.localStorage.removeItem(KEY);
  } catch {
    // intentionally ignore
  }
  await clearAuthCaches();
}
