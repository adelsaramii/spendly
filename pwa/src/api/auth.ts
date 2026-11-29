/**
 * Typed wrappers around the `/api/v1/auth/**` endpoints.
 *
 * ac_ffe63a64: every request body and response shape in this file is imported
 * from the generated OpenAPI types under `./generated/api.d.ts`. No shape is
 * declared inline — if the contract moves, `npm run api:gen` picks it up.
 */
import createClient from 'openapi-fetch';
import type { components, paths } from './generated/api';

/** Request/response aliases pulled straight from the generated spec. */
export type AuthResponse = components['schemas']['AuthResponse'];
export type RefreshResponse = components['schemas']['RefreshResponse'];
export type LoginRequest = components['schemas']['LoginRequest'];
export type RegisterRequest = components['schemas']['RegisterRequest'];
export type RefreshRequest = components['schemas']['RefreshRequest'];
export type LogoutRequest = components['schemas']['LogoutRequest'];
export type ApiUser = components['schemas']['User'];
export type ApiError = components['schemas']['ErrorResponse'];

/**
 * Shared, typed openapi-fetch client. openapi-fetch resolves paths through
 * `new URL(path, baseUrl)` so the baseUrl must be absolute. In the browser
 * we anchor to the current origin — same-origin backend in prod, Vite proxy
 * in dev. In jsdom unit tests `window.location.origin` is populated too
 * (`http://localhost:3000`), so the client works there without extra setup.
 */
function resolveBaseUrl(): string {
  if (typeof window !== 'undefined' && window.location?.origin) {
    return window.location.origin;
  }
  return 'http://localhost';
}

// The `fetch` option is a thin trampoline that resolves the current
// `globalThis.fetch` on every call, so vitest/MSW stubs that swap the global
// after module load still take effect.
export const apiClient = createClient<paths>({
  baseUrl: resolveBaseUrl(),
  fetch: (input) => globalThis.fetch(input),
});

export interface AuthApiError extends Error {
  status: number;
  code?: string;
}

function toAuthError(status: number, body: unknown, fallback: string): AuthApiError {
  const parsed = (body && typeof body === 'object' ? body : {}) as Partial<ApiError>;
  const err = new Error(parsed.message ?? fallback) as AuthApiError;
  err.status = status;
  err.code = parsed.error;
  return err;
}

export async function loginRequest(body: LoginRequest): Promise<AuthResponse> {
  const { data, error, response } = await apiClient.POST('/api/v1/auth/login', {
    body,
  });
  if (error || !data) {
    throw toAuthError(response.status, error, 'Sign in failed');
  }
  return data;
}

export async function registerRequest(body: RegisterRequest): Promise<AuthResponse> {
  const { data, error, response } = await apiClient.POST('/api/v1/auth/register', {
    body,
  });
  if (error || !data) {
    throw toAuthError(response.status, error, 'Registration failed');
  }
  return data;
}

export async function refreshRequest(body: RefreshRequest): Promise<RefreshResponse> {
  const { data, error, response } = await apiClient.POST('/api/v1/auth/refresh', {
    body,
  });
  if (error || !data) {
    throw toAuthError(response.status, error, 'Refresh failed');
  }
  return data;
}

export async function logoutRequest(body: LogoutRequest): Promise<void> {
  const { error, response } = await apiClient.POST('/api/v1/auth/logout', {
    body,
  });
  // The backend returns 204 on success; openapi-fetch surfaces non-2xx bodies
  // in `error`. We swallow any error here — logout is idempotent client-side.
  if (error && response.status >= 500) {
    throw toAuthError(response.status, error, 'Logout failed');
  }
}
