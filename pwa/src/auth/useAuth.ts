/**
 * `useAuth` lives in its own file so AuthProvider.tsx only exports React
 * components — this is what keeps Vite's react-refresh happy under the
 * `react-refresh/only-export-components` rule.
 */
import { useContext } from 'react';
import { AuthContext, type AuthContextValue } from './AuthContext';

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within an <AuthProvider>');
  }
  return ctx;
}
