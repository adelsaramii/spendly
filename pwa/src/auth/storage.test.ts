import { describe, it, expect, beforeEach, vi } from 'vitest';
import {
  clearAuthCaches,
  clearAuthToken,
  readAuthToken,
  writeAuthToken,
} from './storage';

beforeEach(() => {
  window.localStorage.clear();
});

describe('auth storage', () => {
  it('round-trips a token through localStorage', () => {
    writeAuthToken('abc');
    expect(readAuthToken()).toBe('abc');
  });

  it('returns null when no token is stored', () => {
    expect(readAuthToken()).toBeNull();
  });

  it('clearAuthToken removes the token and invokes cache cleanup', async () => {
    writeAuthToken('abc');
    window.localStorage.setItem('spendly:lastSyncedAt', '1700000000000');

    const deleteSpy = vi.fn().mockResolvedValue(true);
    // jsdom has no CacheStorage; stub the global.
    vi.stubGlobal('caches', {
      delete: deleteSpy,
    } as unknown as CacheStorage);

    await clearAuthToken();

    expect(readAuthToken()).toBeNull();
    expect(window.localStorage.getItem('spendly:lastSyncedAt')).toBeNull();
    expect(deleteSpy).toHaveBeenCalledWith('spendly-api-get');

    vi.unstubAllGlobals();
  });

  it('clearAuthCaches is a safe no-op when CacheStorage is undefined', async () => {
    window.localStorage.setItem('spendly:lastSyncedAt', '1');
    // Ensure `caches` is undefined.
    vi.stubGlobal('caches', undefined);

    await expect(clearAuthCaches()).resolves.toBeUndefined();
    // lastSynced is still cleared via localStorage branch.
    expect(window.localStorage.getItem('spendly:lastSyncedAt')).toBeNull();

    vi.unstubAllGlobals();
  });
});
