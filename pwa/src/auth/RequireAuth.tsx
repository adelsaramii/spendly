/**
 * Route guard that redirects unauthenticated visitors to /signin, preserving
 * the intended destination in `?from=<path>` so the Sign In screen can bounce
 * back after a successful login.
 *
 * Satisfies ac_e619b16f.
 */
import { Navigate, useLocation } from 'react-router-dom';
import type { ReactNode } from 'react';
import { useAuth } from './useAuth';

export interface RequireAuthProps {
  children: ReactNode;
}

export function RequireAuth({ children }: RequireAuthProps): JSX.Element {
  const { isAuthenticated, isBootstrapping } = useAuth();
  const location = useLocation();

  // While we are still probing the stored refresh token, render nothing. A
  // flash of /signin here would be confusing for a user who just reloaded a
  // valid session.
  if (isBootstrapping) {
    return <></>;
  }

  if (!isAuthenticated) {
    const from = `${location.pathname}${location.search}`;
    const search = new URLSearchParams({ from }).toString();
    return <Navigate to={`/signin?${search}`} replace />;
  }

  return <>{children}</>;
}

export default RequireAuth;
