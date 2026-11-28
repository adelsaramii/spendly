import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import OfflineBanner from './OfflineBanner';

function setNavigatorOnLine(online: boolean): void {
  Object.defineProperty(window.navigator, 'onLine', {
    configurable: true,
    get: () => online,
  });
}

beforeEach(() => {
  setNavigatorOnLine(true);
  window.localStorage.clear();
});

afterEach(() => {
  setNavigatorOnLine(true);
});

describe('OfflineBanner', () => {
  it('renders nothing when the browser reports online', () => {
    setNavigatorOnLine(true);
    const { container } = render(<OfflineBanner />);
    expect(container.firstChild).toBeNull();
    expect(screen.queryByTestId('offline-banner')).toBeNull();
  });

  it('renders the banner when an offline event fires', () => {
    setNavigatorOnLine(true);
    render(<OfflineBanner />);
    expect(screen.queryByTestId('offline-banner')).toBeNull();

    // Flip to offline and dispatch the browser event.
    act(() => {
      setNavigatorOnLine(false);
      window.dispatchEvent(new Event('offline'));
    });

    const banner = screen.getByTestId('offline-banner');
    expect(banner).toBeInTheDocument();
    expect(banner).toHaveTextContent(/You'?re offline\. Showing cached data\./);
  });

  it('hides the banner again when the online event fires', () => {
    setNavigatorOnLine(false);
    render(<OfflineBanner />);
    expect(screen.getByTestId('offline-banner')).toBeInTheDocument();

    act(() => {
      setNavigatorOnLine(true);
      window.dispatchEvent(new Event('online'));
    });

    expect(screen.queryByTestId('offline-banner')).toBeNull();
  });

  it('exposes role=status and aria-live=polite for assistive tech (ac_d59ca8b0)', () => {
    setNavigatorOnLine(false);
    render(<OfflineBanner />);
    const banner = screen.getByTestId('offline-banner');
    expect(banner).toHaveAttribute('role', 'status');
    expect(banner).toHaveAttribute('aria-live', 'polite');
  });

  it('shows the last-synced timestamp when one is stored', () => {
    // Freeze "now" so the formatter output is stable.
    const fixed = new Date('2026-11-28T15:42:00').getTime();
    window.localStorage.setItem('spendly:lastSyncedAt', String(fixed));
    setNavigatorOnLine(false);

    render(<OfflineBanner />);
    const stamp = screen.getByTestId('offline-last-synced');
    expect(stamp).toHaveTextContent(/Last synced at/);
  });

  it('wires both online and offline listeners and cleans them up', () => {
    const addSpy = vi.spyOn(window, 'addEventListener');
    const removeSpy = vi.spyOn(window, 'removeEventListener');

    const { unmount } = render(<OfflineBanner />);

    const addedEvents = addSpy.mock.calls.map((call) => call[0]);
    expect(addedEvents).toContain('online');
    expect(addedEvents).toContain('offline');

    unmount();

    const removedEvents = removeSpy.mock.calls.map((call) => call[0]);
    expect(removedEvents).toContain('online');
    expect(removedEvents).toContain('offline');

    addSpy.mockRestore();
    removeSpy.mockRestore();
  });
});
