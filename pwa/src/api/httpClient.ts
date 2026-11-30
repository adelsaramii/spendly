/**
 * Authenticated fetch wrapper. Attaches the current access token, and on 401
 * silently rotates the refresh token (POST /auth/refresh) and retries the
 * original request exactly ONCE. All concurrent 401s share a single in-flight
 * refresh promise so five parallel calls do not burn five refresh tokens
 * (and race themselves into revoked state).
 *
 * Satisfies ac_418af01d.
 */
import { refreshRequest, type RefreshResponse } from './auth';

/** Returned from AuthProvider.getAuthState — all fields are nullable. */
export interface AuthStateSnapshot {
  accessToken: string | null;
  refreshToken: string | null;
}

/** Callbacks the http client delegates back to the AuthProvider. */
export interface AuthBridge {
  /** Current access + refresh token at call time. */
  getAuthState: () => AuthStateSnapshot;
  /** Store a fresh token pair returned by POST /auth/refresh. */
  onTokensRefreshed: (tokens: RefreshResponse) => void;
  /** Called when refresh itself returns 401 → clear local auth state. */
  onRefreshFailed: () => void;
}

let bridge: AuthBridge | null = null;
let inflightRefresh: Promise<RefreshResponse | null> | null = null;

export function installAuthBridge(next: AuthBridge | null): void {
  bridge = next;
}

/**
 * Exposed for tests. In production the bridge is set by AuthProvider on mount.
 */
export function _getBridge(): AuthBridge | null {
  return bridge;
}

async function performRefresh(refreshToken: string): Promise<RefreshResponse | null> {
  if (inflightRefresh) return inflightRefresh;
  inflightRefresh = (async () => {
    try {
      const tokens = await refreshRequest({ refresh_token: refreshToken });
      bridge?.onTokensRefreshed(tokens);
      return tokens;
    } catch {
      bridge?.onRefreshFailed();
      return null;
    } finally {
      inflightRefresh = null;
    }
  })();
  return inflightRefresh;
}

function withAuthorization(init: RequestInit, token: string | null): RequestInit {
  if (!token) return init;
  const headers = new Headers(init.headers ?? {});
  headers.set('Authorization', `Bearer ${token}`);
  return { ...init, headers };
}

/**
 * Authenticated fetch. Prefer this for any `/api/v1/*` call that is NOT an
 * auth endpoint. The auth endpoints themselves use the raw `apiClient` in
 * `./auth.ts` because they must not loop through refresh.
 */
export async function authFetch(
  input: RequestInfo | URL,
  init: RequestInit = {}
): Promise<Response> {
  const current = bridge?.getAuthState() ?? { accessToken: null, refreshToken: null };
  let response = await fetch(input, withAuthorization(init, current.accessToken));

  if (response.status !== 401) {
    return response;
  }

  // Avoid recursing forever if the retry path also 401s.
  if ((init as { _retried?: boolean })._retried) {
    bridge?.onRefreshFailed();
    return response;
  }

  const refreshTokenAtStart = current.refreshToken;
  if (!refreshTokenAtStart) {
    bridge?.onRefreshFailed();
    return response;
  }

  const refreshed = await performRefresh(refreshTokenAtStart);
  if (!refreshed) {
    return response;
  }

  const retryInit: RequestInit & { _retried?: boolean } = {
    ...init,
    _retried: true,
  };
  response = await fetch(input, withAuthorization(retryInit, refreshed.access_token));
  return response;
}
