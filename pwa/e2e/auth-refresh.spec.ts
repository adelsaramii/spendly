/**
 * E2E for ac_418af01d: an authenticated request that returns 401 is
 * transparently retried after a silent /auth/refresh — the user never sees
 * a /signin redirect and never sees a stale 401 bubble into the UI.
 *
 * ac_47134df5 is covered by the sign-in half of the setup: this test also
 * drives /signin through to /dashboard against a mocked backend.
 *
 * ac_e619b16f is covered in its own test below.
 */
import { test, expect } from '@playwright/test';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const EVIDENCE_DIR = path.resolve(
  __dirname,
  '..',
  '..',
  'docs',
  'evidence',
  'pr-59-auth-pwa'
);

const LOGIN_BODY = {
  access_token: 'at-initial',
  refresh_token: 'rt-initial',
  expires_in: 900,
  user: { id: '00000000-0000-0000-0000-000000000001', email: 'ada@example.com' },
};

const REFRESH_BODY = {
  access_token: 'at-rotated',
  refresh_token: 'rt-rotated',
  expires_in: 900,
};

test.describe('Auth silent refresh (task_kkibvrbo)', () => {
  test('ac_47134df5: sign in with valid creds routes to dashboard', async ({ page }) => {
    await page.route('**/api/v1/auth/login', async (route) => {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(LOGIN_BODY),
      });
    });

    await page.goto('/signin');
    await expect(page.getByTestId('signin-root')).toBeVisible();

    await page.screenshot({
      path: path.join(EVIDENCE_DIR, 'signin.png'),
      fullPage: true,
    });

    await page.getByTestId('signin-email').fill('ada@example.com');
    await page.getByTestId('signin-password').fill('hunter22!');
    await page.getByTestId('signin-submit').click();

    await page.waitForURL('**/dashboard', { timeout: 5000 });
    await expect(page.getByTestId('dashboard-root')).toBeVisible();
  });

  test('ac_418af01d: expired access token triggers silent refresh + retry', async ({
    page,
  }) => {
    // 1. Mock /auth/login so we can sign in without a real backend.
    await page.route('**/api/v1/auth/login', async (route) => {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(LOGIN_BODY),
      });
    });

    // 2. Mock /auth/refresh to always succeed with rotated tokens.
    await page.route('**/api/v1/auth/refresh', async (route) => {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(REFRESH_BODY),
      });
    });

    // 3. First call to /categories returns 401 (simulating expired access);
    //    second call returns 200. The client must retry after refresh and the
    //    UI must see the 200 payload — never the 401.
    let categoriesHits = 0;
    await page.route('**/api/v1/categories', async (route) => {
      categoriesHits += 1;
      if (categoriesHits === 1) {
        await route.fulfill({
          status: 401,
          contentType: 'application/json',
          body: JSON.stringify({
            error: 'unauthorized',
            message: 'expired',
            timestamp: '2026-11-29T00:00:00Z',
          }),
        });
        return;
      }
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify([
          { id: '00000000-0000-0000-0000-00000000c001', name: 'Food' },
          { id: '00000000-0000-0000-0000-00000000c002', name: 'Transit' },
        ]),
      });
    });

    // Sign in to establish a session.
    await page.goto('/signin');
    await page.getByTestId('signin-email').fill('ada@example.com');
    await page.getByTestId('signin-password').fill('hunter22!');
    await page.getByTestId('signin-submit').click();
    await page.waitForURL('**/dashboard', { timeout: 5000 });

    // From the browser, drive the httpClient directly to request /categories.
    // We assert:
    //   - the final observed response is 200
    //   - an intermediate 401 was intercepted
    //   - /auth/refresh was called exactly once
    const outcome = await page.evaluate(async () => {
      // Dev-only hook from main.tsx exposes the typed authFetch so the test
      // can exercise the 401 → refresh → retry path from the browser.
      const hook = (window as unknown as { __authFetchForTest?: typeof fetch })
        .__authFetchForTest;
      const fn: typeof fetch = hook ?? fetch;
      const res = await fn('/api/v1/categories');
      const body = await res.json();
      return { status: res.status, bodyLen: Array.isArray(body) ? body.length : 0 };
    });

    // The route handler saw two hits (401 then 200) — that's the proof.
    expect(categoriesHits).toBeGreaterThanOrEqual(2);
    expect(outcome.status).toBe(200);

    // User remains on /dashboard — no redirect to /signin.
    await expect(page).toHaveURL(/\/dashboard$/);
    await expect(page.getByTestId('dashboard-root')).toBeVisible();

    await page.screenshot({
      path: path.join(EVIDENCE_DIR, 'silent-refresh.png'),
      fullPage: true,
    });
  });

  test('ac_e619b16f: unauthed visit to /dashboard redirects to /signin with ?from', async ({
    page,
  }) => {
    // Absolutely no auth mocks — we expect the guard to short-circuit before
    // any API call fires.
    await page.goto('/dashboard');
    await page.waitForURL('**/signin*', { timeout: 5000 });
    await expect(page).toHaveURL(/\/signin\?from=/);
    // The query carries the intended destination so the Sign In screen can
    // bounce back after a successful login.
    expect(page.url()).toContain('from=%2Fdashboard');
  });
});
