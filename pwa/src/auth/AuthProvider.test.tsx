/**
 * Unit tests for AuthProvider: login happy path + logout clears state.
 * Covers ac_47134df5 at the hook level — the full navigation flow is asserted
 * by the Playwright suite.
 */
import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest';
import { act, render, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { AuthProvider } from './AuthProvider';
import { REFRESH_TOKEN_STORAGE_KEY, type AuthContextValue } from './AuthContext';
import { useAuth } from './useAuth';

function TestHarness({
  onReady,
}: {
  onReady: (ctx: AuthContextValue) => void;
}): JSX.Element {
  const ctx = useAuth();
  onReady(ctx);
  return <span data-testid="harness">{ctx.isAuthenticated ? 'auth' : 'anon'}</span>;
}

function mockFetchSequence(responses: Array<[number, unknown]>): ReturnType<typeof vi.fn> {
  const fn = vi.fn();
  for (const [status, body] of responses) {
    fn.mockResolvedValueOnce(
      new Response(body == null ? null : JSON.stringify(body), {
        status,
        headers: body == null ? {} : { 'content-type': 'application/json' },
      })
    );
  }
  return fn;
}

const AUTH_RESPONSE = {
  access_token: 'at-1',
  refresh_token: 'rt-1',
  expires_in: 900,
  user: { id: '00000000-0000-0000-0000-000000000001', email: 'ada@example.com' },
};

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('AuthProvider', () => {
  it('login populates user, access token, and persists the refresh token', async () => {
    const fetchMock = mockFetchSequence([[200, AUTH_RESPONSE]]);
    vi.stubGlobal('fetch', fetchMock);

    const ref: { current: AuthContextValue | null } = { current: null };
    render(
      <MemoryRouter>
        <AuthProvider>
          <TestHarness
            onReady={(ctx) => {
              ref.current = ctx;
            }}
          />
        </AuthProvider>
      </MemoryRouter>
    );
    const captured = (): AuthContextValue => {
      if (!ref.current) throw new Error('AuthContext never materialised');
      return ref.current;
    };

    await waitFor(() => expect(captured().isBootstrapping).toBe(false));
    expect(captured().isAuthenticated).toBe(false);

    await act(async () => {
      await captured().login('ada@example.com', 'hunter22!');
    });

    expect(fetchMock).toHaveBeenCalledTimes(1);
    const req = fetchMock.mock.calls[0][0] as Request;
    expect(req.url).toContain('/api/v1/auth/login');
    const parsedBody = await req.clone().json();
    expect(parsedBody).toEqual({
      email: 'ada@example.com',
      password: 'hunter22!',
    });

    await waitFor(() => expect(captured().isAuthenticated).toBe(true));
    expect(captured().user?.email).toBe('ada@example.com');
    expect(captured().accessToken).toBe('at-1');
    expect(window.localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY)).toBe('rt-1');

    vi.unstubAllGlobals();
  });

  it('logout posts to /auth/logout, clears state and clears the stored refresh token', async () => {
    const fetchMock = mockFetchSequence([
      [200, AUTH_RESPONSE],
      [204, null],
    ]);
    vi.stubGlobal('fetch', fetchMock);

    const ref: { current: AuthContextValue | null } = { current: null };
    render(
      <MemoryRouter>
        <AuthProvider>
          <TestHarness
            onReady={(ctx) => {
              ref.current = ctx;
            }}
          />
        </AuthProvider>
      </MemoryRouter>
    );
    const captured = (): AuthContextValue => {
      if (!ref.current) throw new Error('AuthContext never materialised');
      return ref.current;
    };

    await waitFor(() => expect(captured().isBootstrapping).toBe(false));

    await act(async () => {
      await captured().login('ada@example.com', 'hunter22!');
    });
    await waitFor(() => expect(captured().isAuthenticated).toBe(true));

    await act(async () => {
      await captured().logout();
    });

    await waitFor(() => expect(captured().isAuthenticated).toBe(false));
    expect(captured().user).toBeNull();
    expect(captured().accessToken).toBeNull();
    expect(window.localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY)).toBeNull();

    // The second fetch should be the logout call.
    expect(fetchMock).toHaveBeenCalledTimes(2);
    const logoutReq = fetchMock.mock.calls[1][0] as Request;
    expect(logoutReq.url).toContain('/api/v1/auth/logout');

    vi.unstubAllGlobals();
  });

  it('bootstraps from a stored refresh token on mount', async () => {
    window.localStorage.setItem(REFRESH_TOKEN_STORAGE_KEY, 'rt-stored');
    const fetchMock = mockFetchSequence([
      [200, { access_token: 'at-boot', refresh_token: 'rt-boot', expires_in: 900 }],
    ]);
    vi.stubGlobal('fetch', fetchMock);

    const ref: { current: AuthContextValue | null } = { current: null };
    render(
      <MemoryRouter>
        <AuthProvider>
          <TestHarness
            onReady={(ctx) => {
              ref.current = ctx;
            }}
          />
        </AuthProvider>
      </MemoryRouter>
    );
    const captured = (): AuthContextValue => {
      if (!ref.current) throw new Error('AuthContext never materialised');
      return ref.current;
    };

    await waitFor(() => expect(captured().isAuthenticated).toBe(true));
    expect(captured().accessToken).toBe('at-boot');
    expect(window.localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY)).toBe('rt-boot');

    vi.unstubAllGlobals();
  });

  it('clears the stored refresh token if boot refresh is rejected', async () => {
    window.localStorage.setItem(REFRESH_TOKEN_STORAGE_KEY, 'rt-stale');
    const fetchMock = mockFetchSequence([
      [401, { error: 'invalid_token', message: 'bad', timestamp: '2026-11-29T00:00:00Z' }],
    ]);
    vi.stubGlobal('fetch', fetchMock);

    const ref: { current: AuthContextValue | null } = { current: null };
    render(
      <MemoryRouter>
        <AuthProvider>
          <TestHarness
            onReady={(ctx) => {
              ref.current = ctx;
            }}
          />
        </AuthProvider>
      </MemoryRouter>
    );
    const captured = (): AuthContextValue => {
      if (!ref.current) throw new Error('AuthContext never materialised');
      return ref.current;
    };

    await waitFor(() => expect(captured().isBootstrapping).toBe(false));
    expect(captured().isAuthenticated).toBe(false);
    expect(window.localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY)).toBeNull();

    vi.unstubAllGlobals();
  });
});
