import { describe, it, expect, beforeEach } from 'vitest';
import {
  formatLastSynced,
  readLastSyncedAt,
  writeLastSyncedAt,
} from './lastSynced';

beforeEach(() => {
  window.localStorage.clear();
});

describe('lastSynced helper', () => {
  it('returns null when nothing has been written', () => {
    expect(readLastSyncedAt()).toBeNull();
  });

  it('round-trips a timestamp through localStorage', () => {
    const now = Date.now();
    writeLastSyncedAt(now);
    expect(readLastSyncedAt()).toBe(now);
  });

  it('ignores non-numeric garbage in storage', () => {
    window.localStorage.setItem('spendly:lastSyncedAt', 'not-a-number');
    expect(readLastSyncedAt()).toBeNull();
  });

  it('ignores zero or negative timestamps', () => {
    window.localStorage.setItem('spendly:lastSyncedAt', '0');
    expect(readLastSyncedAt()).toBeNull();
  });

  it('formatLastSynced returns null for null input', () => {
    expect(formatLastSynced(null)).toBeNull();
  });

  it('formatLastSynced returns a non-empty short time string', () => {
    const fixed = new Date('2026-11-28T15:42:00').getTime();
    const out = formatLastSynced(fixed);
    expect(out).toBeTruthy();
    expect(typeof out).toBe('string');
    expect((out as string).length).toBeGreaterThan(0);
  });
});
