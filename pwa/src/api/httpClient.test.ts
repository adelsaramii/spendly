/**
 * Unit tests for the silent-refresh logic in `httpClient.ts`.
 *
 * Covers the mechanical half of ac_418af01d: a 401 triggers a refresh and
 * the original request is retried once. Concurrent 401s share a single
 * in-flight refresh. The end-to-end UI behaviour is asserted in the
 * Playwright suite.
 */
import { describe, it, expect, afterEach, vi } from 'vitest';
import { authFetch, installAuthBridge } from './httpClient';

function jsonResponse(status: number, body: unknown): Response {
  return new Response(body == null ? null : JSON.stringify(body), {
    status,
    headers: body == null ? {} : { 'content-type': 'application/json' },
  });
}

interface Bridge {
  accessToken: string | null;
  refreshToken: string | null;
  tokenRefreshes: number;
  refreshFailures: number;
}

function makeBridge(initial: { access: string | null; refresh: string | null }): Bridge {
  const state: Bridge = {
    accessToken: initial.access,
    refreshToken: initial.refresh,
    tokenRefreshes: 0,
    refreshFailures: 0,
  };
  installAuthBridge({
    getAuthState: () => ({
      accessToken: state.accessToken,
      refreshToken: state.refreshToken,
    }),
    onTokensRefreshed: (tokens) => {
      state.accessToken = tokens.access_token;
      state.refreshToken = tokens.refresh_token;
      state.tokenRefreshes += 1;
    },
    onRefreshFailed: () => {
      state.accessToken = null;
      state.refreshToken = null;
      state.refreshFailures += 1;
    },
  });
  return state;
}

afterEach(() => {
  installAuthBridge(null);
  vi.restoreAllMocks();
});

describe('authFetch silent refresh', () => {
  it('attaches the access token and returns the response untouched when it is not 401', async () => {
    const bridge = makeBridge({ access: 'at-ok', refresh: 'rt-ok' });
    const fetchMock = vi.fn().mockResolvedValueOnce(jsonResponse(200, { ok: true }));
    vi.stubGlobal('fetch', fetchMock);

    const response = await authFetch('/api/v1/categories');
    expect(response.status).toBe(200);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const init = fetchMock.mock.calls[0][1] as RequestInit;
    expect(new Headers(init.headers ?? {}).get('authorization')).toBe('Bearer at-ok');
    expect(bridge.tokenRefreshes).toBe(0);

    vi.unstubAllGlobals();
  });

  it('on 401 refreshes once and retries the original request with the new access token', async () => {
    const bridge = makeBridge({ access: 'at-old', refresh: 'rt-1' });
    const fetchMock = vi.fn();
    fetchMock.mockResolvedValueOnce(jsonResponse(401, { error: 'unauthorized' }));
    fetchMock.mockResolvedValueOnce(
      jsonResponse(200, { access_token: 'at-new', refresh_token: 'rt-2', expires_in: 900 })
    );
    fetchMock.mockResolvedValueOnce(jsonResponse(200, [{ id: 'c1', name: 'Food' }]));
    vi.stubGlobal('fetch', fetchMock);

    const response = await authFetch('/api/v1/categories');
    expect(response.status).toBe(200);
    expect(fetchMock).toHaveBeenCalledTimes(3);

    // Call #2 is the refresh (openapi-fetch passes a Request object).
    const refreshCall = fetchMock.mock.calls[1][0];
    const refreshUrl =
      refreshCall instanceof Request ? refreshCall.url : String(refreshCall);
    expect(refreshUrl).toContain('/api/v1/auth/refresh');

    // Call #3 is the retried original, now with the NEW bearer.
    const retryInit = fetchMock.mock.calls[2][1] as RequestInit;
    expect(new Headers(retryInit.headers ?? {}).get('authorization')).toBe('Bearer at-new');

    expect(bridge.tokenRefreshes).toBe(1);
    expect(bridge.accessToken).toBe('at-new');
    expect(bridge.refreshToken).toBe('rt-2');
    expect(bridge.refreshFailures).toBe(0);

    vi.unstubAllGlobals();
  });

  it('when refresh itself 401s, surfaces the original 401 and signals refresh failed', async () => {
    const bridge = makeBridge({ access: 'at-old', refresh: 'rt-dead' });
    const fetchMock = vi.fn();
    fetchMock.mockResolvedValueOnce(jsonResponse(401, { error: 'unauthorized' }));
    fetchMock.mockResolvedValueOnce(jsonResponse(401, { error: 'invalid_token' }));
    vi.stubGlobal('fetch', fetchMock);

    const response = await authFetch('/api/v1/categories');
    expect(response.status).toBe(401);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(bridge.refreshFailures).toBe(1);
    expect(bridge.accessToken).toBeNull();
    expect(bridge.refreshToken).toBeNull();

    vi.unstubAllGlobals();
  });

  it('concurrent 401s share a single in-flight refresh promise', async () => {
    makeBridge({ access: 'at-old', refresh: 'rt-shared' });

    let refreshResolve: ((value: Response) => void) | undefined;
    const refreshPromise = new Promise<Response>((resolve) => {
      refreshResolve = resolve;
    });

    const asUrl = (input: unknown): string => {
      if (input instanceof Request) return input.url;
      if (typeof input === 'string') return input;
      if (input instanceof URL) return input.toString();
      return String(input);
    };
    const fetchMock = vi.fn((input: RequestInfo | URL) => {
      const url = asUrl(input);
      if (url.includes('/auth/refresh')) {
        return refreshPromise;
      }
      // Three concurrent first-pass calls all 401; after the shared refresh
      // resolves, the three retries all succeed. So app-call #1-#3 → 401 and
      // #4-#6 → 200.
      const appCallsBefore = fetchMock.mock.calls.filter(
        (c) => !asUrl(c[0]).includes('/auth/refresh')
      ).length;
      if (appCallsBefore < 3) {
        return Promise.resolve(jsonResponse(401, { error: 'unauthorized' }));
      }
      return Promise.resolve(jsonResponse(200, { ok: true }));
    });
    vi.stubGlobal('fetch', fetchMock);

    // Fire three requests concurrently.
    const trio = Promise.all([
      authFetch('/api/v1/categories'),
      authFetch('/api/v1/expenses'),
      authFetch('/api/v1/settings'),
    ]);

    // All three should be waiting on the single refresh.
    await Promise.resolve();
    await Promise.resolve();
    expect(refreshResolve).toBeDefined();

    // Resolve the single refresh — all three retries should fire now.
    refreshResolve!(
      jsonResponse(200, { access_token: 'at-shared', refresh_token: 'rt-shared-2', expires_in: 900 })
    );

    const results = await trio;
    expect(results.map((r) => r.status)).toEqual([200, 200, 200]);

    // Exactly one refresh call across the three concurrent 401s.
    const refreshCalls = fetchMock.mock.calls.filter((c) =>
      asUrl(c[0]).includes('/auth/refresh')
    );
    expect(refreshCalls).toHaveLength(1);

    vi.unstubAllGlobals();
  });
});
