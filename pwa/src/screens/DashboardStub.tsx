import { useEffect } from 'react';
import { writeLastSyncedAt } from '../sync/lastSynced';

export function DashboardStub(): JSX.Element {
  useEffect(() => {
    // Record a sync timestamp on each successful mount. A later ticket will
    // replace this with a hook into the TanStack Query cache so the stamp
    // only advances on real network success.
    writeLastSyncedAt();
  }, []);

  return (
    <main style={{ padding: 24 }} data-testid="dashboard-root">
      <h1>Dashboard</h1>
      <p>Replaced by the Dashboard ticket.</p>
    </main>
  );
}

export default DashboardStub;
