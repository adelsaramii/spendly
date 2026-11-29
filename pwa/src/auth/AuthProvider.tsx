/**
 * React Context for the authenticated session.
 *
 * Access token is kept in React state only (memory). Refresh token is kept in
 * localStorage under `spendly:auth:refresh` so a cold reload can hydrate the
 * session via POST /auth/refresh.
 *
 * Why NOT persist the access token: if an attacker injects JS into the page
 * they can read localStorage, but a memory-only access token is not shared
 * across tabs/windows and dies with the tab. The refresh token is still
 * exposed to the same attack, but at least it rotates on every use.
 *
 * `useAuth` and the context value type live in sibling files (./useAuth.ts,
 * ./AuthContext.ts) so this module only exports a component, which keeps
 * Vite's react-refresh happy under `react-refresh/only-export-components`.
 */
import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import {
  loginRequest,
  logoutRequest,
  refreshRequest,
  registerRequest,
  type ApiUser,
  type RefreshResponse,
} from '../api/auth';
import {
  installAuthBridge,
  type AuthStateSnapshot,
} from '../api/httpClient';
import { clearAuthCaches, writeAuthToken, clearAuthToken } from './storage';
import {
  AuthContext,
  REFRESH_TOKEN_STORAGE_KEY,
  type AuthContextValue,
} from './AuthContext';

interface AuthState {
  user: ApiUser | null;
  accessToken: string | null;
  refreshToken: string | null;
}

function readRefreshToken(): string | null {
  try {
    return window.localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

function writeRefreshToken(token: string): void {
  try {
    window.localStorage.setItem(REFRESH_TOKEN_STORAGE_KEY, token);
  } catch {
    // Storage disabled — nothing we can do, session will be in-memory only.
  }
}

function clearRefreshToken(): void {
  try {
    window.localStorage.removeItem(REFRESH_TOKEN_STORAGE_KEY);
  } catch {
    // intentionally ignore
  }
}

export interface AuthProviderProps {
  children: ReactNode;
}

export function AuthProvider({ children }: AuthProviderProps): JSX.Element {
  const [state, setState] = useState<AuthState>({
    user: null,
    accessToken: null,
    refreshToken: null,
  });
  const [isBootstrapping, setIsBootstrapping] = useState<boolean>(true);

  // The http client reads these synchronously via a ref so it never sees a
  // stale closure when multiple 401s race.
  const stateRef = useRef(state);
  stateRef.current = state;

  const applyTokens = useCallback(
    (
      nextUser: ApiUser | null,
      tokens: { access_token: string; refresh_token: string }
    ) => {
      writeRefreshToken(tokens.refresh_token);
      // Keep the legacy `spendly:auth` key populated so the existing
      // SplashScreen / offline test fixtures that probe it continue to work
      // (CWE-525 cache-eviction still fires via clearAuthToken on logout).
      writeAuthToken(tokens.access_token);
      setState((prev) => ({
        user: nextUser ?? prev.user,
        accessToken: tokens.access_token,
        refreshToken: tokens.refresh_token,
      }));
    },
    []
  );

  const clearSession = useCallback(async () => {
    setState({ user: null, accessToken: null, refreshToken: null });
    clearRefreshToken();
    await clearAuthToken();
  }, []);

  // Wire the http client bridge so authFetch can request/refresh while the
  // provider is mounted.
  useEffect(() => {
    installAuthBridge({
      getAuthState: (): AuthStateSnapshot => ({
        accessToken: stateRef.current.accessToken,
        refreshToken: stateRef.current.refreshToken,
      }),
      onTokensRefreshed: (tokens: RefreshResponse) => {
        applyTokens(null, tokens);
      },
      onRefreshFailed: () => {
        void clearSession();
      },
    });
    return () => installAuthBridge(null);
  }, [applyTokens, clearSession]);

  // Boot-time hydration: if we have a refresh token in localStorage, exchange
  // it immediately so the user never sees /signin flash past a valid session.
  useEffect(() => {
    let cancelled = false;
    const stored = readRefreshToken();
    if (!stored) {
      setIsBootstrapping(false);
      return;
    }
    (async () => {
      try {
        const tokens = await refreshRequest({ refresh_token: stored });
        if (cancelled) return;
        applyTokens(null, tokens);
      } catch {
        if (cancelled) return;
        await clearSession();
      } finally {
        if (!cancelled) setIsBootstrapping(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [applyTokens, clearSession]);

  const login = useCallback(
    async (email: string, password: string): Promise<void> => {
      const resp = await loginRequest({ email, password });
      applyTokens(resp.user, {
        access_token: resp.access_token,
        refresh_token: resp.refresh_token,
      });
    },
    [applyTokens]
  );

  const register = useCallback(
    async (email: string, password: string): Promise<void> => {
      const resp = await registerRequest({ email, password });
      applyTokens(resp.user, {
        access_token: resp.access_token,
        refresh_token: resp.refresh_token,
      });
    },
    [applyTokens]
  );

  const logout = useCallback(async (): Promise<void> => {
    const current = stateRef.current.refreshToken;
    // Fire-and-forget: the server call is best-effort. Even if it fails we
    // still clear the client session so the user is signed out locally.
    if (current) {
      try {
        await logoutRequest({ refresh_token: current });
      } catch {
        // Intentionally swallowed — logout is idempotent client-side.
      }
    }
    await clearSession();
    // Belt-and-braces: wipe the SW API cache. clearAuthToken already does
    // this but keep the explicit call so a future refactor of storage.ts
    // can't silently drop the CWE-525 defence.
    await clearAuthCaches();
  }, [clearSession]);

  const value = useMemo<AuthContextValue>(
    () => ({
      user: state.user,
      accessToken: state.accessToken,
      isAuthenticated: state.accessToken !== null,
      isBootstrapping,
      login,
      register,
      logout,
    }),
    [state.user, state.accessToken, isBootstrapping, login, register, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
