/**
 * ac_60600d12 — @axe-core/playwright against SignIn, Dashboard, Settings.
 *
 * Fails the suite if ANY WCAG 2.1 A or AA violation is reported on any of
 * the three screens. Per-screen JSON reports are written under
 * docs/evidence/pr-task_whkrcpuz-a11y/pwa/ so the audit doc can cite the
 * exact evidence file.
 *
 * The mocked backend uses the same shape as auth-refresh.spec.ts so we can
 * seed a session deterministically and land on /dashboard without touching
 * the real API.
 */
import { test, expect } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';
import path from 'node:path';
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const EVIDENCE_DIR = path.resolve(
  __dirname,
  '..',
  '..',
  'docs',
  'evidence',
  'pr-task_whkrcpuz-a11y',
  'pwa'
);

const LOGIN_BODY = {
  access_token: 'at-a11y',
  refresh_token: 'rt-a11y',
  expires_in: 900,
  user: {
    id: '00000000-0000-0000-0000-00000000a11y',
    email: 'ada@example.com',
  },
};

async function mockAuth(page: import('@playwright/test').Page): Promise<void> {
  await page.route('**/api/v1/auth/login', async (route) => {
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(LOGIN_BODY),
    });
  });
  await page.route('**/api/v1/auth/refresh', async (route) => {
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        access_token: 'at-rotated',
        refresh_token: 'rt-rotated',
        expires_in: 900,
      }),
    });
  });
  await page.route('**/api/v1/auth/logout', async (route) => {
    await route.fulfill({ status: 204, body: '' });
  });
}

async function signIn(page: import('@playwright/test').Page): Promise<void> {
  await page.goto('/signin');
  await page.getByTestId('signin-email').fill('ada@example.com');
  await page.getByTestId('signin-password').fill('hunter22!');
  await page.getByTestId('signin-submit').click();
  await page.waitForURL('**/dashboard', { timeout: 5000 });
}

function writeReport(name: string, body: unknown): void {
  fs.mkdirSync(EVIDENCE_DIR, { recursive: true });
  fs.writeFileSync(
    path.join(EVIDENCE_DIR, `axe-${name}.json`),
    JSON.stringify(body, null, 2),
    'utf8'
  );
}

test.describe('a11y axe (task_whkrcpuz ac_60600d12)', () => {
  test.beforeEach(async ({ page }) => {
    await mockAuth(page);
  });

  test('SignIn: zero WCAG 2.1 AA violations', async ({ page }) => {
    await page.goto('/signin');
    await expect(page.getByTestId('signin-root')).toBeVisible();

    const results = await new AxeBuilder({ page })
      .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
      .analyze();

    writeReport('signin', results);
    expect(
      results.violations,
      `axe violations on SignIn:\n${JSON.stringify(results.violations, null, 2)}`
    ).toEqual([]);
  });

  test('Dashboard: zero WCAG 2.1 AA violations', async ({ page }) => {
    await signIn(page);
    await expect(page.getByTestId('dashboard-root')).toBeVisible();

    const results = await new AxeBuilder({ page })
      .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
      .analyze();

    writeReport('dashboard', results);
    expect(
      results.violations,
      `axe violations on Dashboard:\n${JSON.stringify(results.violations, null, 2)}`
    ).toEqual([]);
  });

  test('Settings: zero WCAG 2.1 AA violations', async ({ page }) => {
    await signIn(page);
    await page.goto('/settings');
    await expect(page.getByTestId('settings-root')).toBeVisible();

    const results = await new AxeBuilder({ page })
      .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
      .analyze();

    writeReport('settings', results);
    expect(
      results.violations,
      `axe violations on Settings:\n${JSON.stringify(results.violations, null, 2)}`
    ).toEqual([]);
  });
});
