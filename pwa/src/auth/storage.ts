/**
 * Thin wrapper around the browser's localStorage auth slot.
 * A later ticket will replace this with a real auth-probe call.
 */
const KEY = 'spendly:auth';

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

export function clearAuthToken(): void {
  try {
    window.localStorage.removeItem(KEY);
  } catch {
    // intentionally ignore
  }
}
