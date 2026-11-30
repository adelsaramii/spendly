/**
 * React Context singleton for the authenticated session.
 *
 * Isolated from AuthProvider.tsx so the provider file only exports a React
 * component (react-refresh/only-export-components rule).
 */
import { createContext } from 'react';
import type { ApiUser } from '../api/auth';

export interface AuthContextValue {
  user: ApiUser | null;
  accessToken: string | null;
  isAuthenticated: boolean;
  /** `true` while the provider is probing an existing refresh token on boot. */
  isBootstrapping: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

/** Storage key for the long-lived refresh token (deliberately NOT the access token). */
export const REFRESH_TOKEN_STORAGE_KEY = 'spendly:auth:refresh';
