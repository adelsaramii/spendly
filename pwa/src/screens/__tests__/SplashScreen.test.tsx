import { describe, it, expect, beforeEach, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Routes, Route } from 'react-router-dom';
import SplashScreen from '../SplashScreen';

function renderSplash() {
  return render(
    <MemoryRouter initialEntries={['/']}>
      <Routes>
        <Route path="/" element={<SplashScreen />} />
        <Route path="/signin" element={<h1>Sign In</h1>} />
        <Route path="/dashboard" element={<h1>Dashboard</h1>} />
      </Routes>
    </MemoryRouter>
  );
}

beforeEach(() => {
  window.localStorage.clear();
  // Default: motion is allowed.
  vi.stubGlobal(
    'matchMedia',
    vi.fn().mockImplementation((query: string) => ({
      matches: false,
      media: query,
      onchange: null,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      dispatchEvent: vi.fn(),
    }))
  );
});

describe('SplashScreen', () => {
  it('renders the Spendly wordmark with aria-busy=true in the default state', () => {
    renderSplash();

    const wordmark = screen.getByRole('heading', { level: 1 });
    expect(wordmark).toHaveTextContent('Spendly');
    expect(wordmark).toHaveAttribute('aria-label', 'Spendly');

    const root = screen.getByTestId('splash-root');
    expect(root).toHaveAttribute('aria-busy', 'true');
    expect(root).toHaveAttribute('data-state', 'default');
  });

  it('navigates to /signin when no auth token is stored', async () => {
    renderSplash();

    await waitFor(
      () => {
        expect(screen.getByRole('heading', { level: 1, name: 'Sign In' })).toBeInTheDocument();
      },
      { timeout: 2000 }
    );
  });

  it('navigates to /dashboard when an auth token is stored', async () => {
    window.localStorage.setItem('spendly:auth:refresh', 'fake-refresh-token');

    renderSplash();

    await waitFor(
      () => {
        expect(screen.getByRole('heading', { level: 1, name: 'Dashboard' })).toBeInTheDocument();
      },
      { timeout: 2000 }
    );
  });

  it('skips the 400ms spinner delay when prefers-reduced-motion is set', async () => {
    vi.stubGlobal(
      'matchMedia',
      vi.fn().mockImplementation((query: string) => ({
        matches: query.includes('prefers-reduced-motion'),
        media: query,
        onchange: null,
        addListener: vi.fn(),
        removeListener: vi.fn(),
        addEventListener: vi.fn(),
        removeEventListener: vi.fn(),
        dispatchEvent: vi.fn(),
      }))
    );

    renderSplash();

    await waitFor(
      () => {
        expect(screen.getByRole('heading', { level: 1, name: 'Sign In' })).toBeInTheDocument();
      },
      { timeout: 500 }
    );
  });
});
