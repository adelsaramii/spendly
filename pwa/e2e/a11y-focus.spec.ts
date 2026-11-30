/**
 * ac_c3e08b72 — asserts that focus is visually indicated on the primary CTA,
 * secondary CTA, and text fields of at least one screen. We use the SignIn
 * screen (primary CTA = submit, secondary CTA path = none — covered by
 * Settings back/signout pair below) plus the Settings screen.
 *
 * Rather than only compare pixel snapshots (brittle across font-render
 * changes in CI), we assert on the computed outline/box-shadow — this is
 * the a11y-observable property. A separate pixel snapshot is captured as
 * evidence for human review.
 */
import { test, expect, type Page, type Locator } from '@playwright/test';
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
  'pr-task_whkrcpuz-a11y',
  'pwa'
);

const LOGIN_BODY = {
  access_token: 'at-focus',
  refresh_token: 'rt-focus',
  expires_in: 900,
  user: {
    id: '00000000-0000-0000-0000-00000000focu',
    email: 'ada@example.com',
  },
};

async function mockAuth(page: Page): Promise<void> {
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
        access_token: 'at-rot',
        refresh_token: 'rt-rot',
        expires_in: 900,
      }),
    });
  });
}

/**
 * Walk Tab until `data-testid` is focused, then read focus styles.
 * The `:focus-visible` pseudo-class only engages for keyboard-triggered
 * focus (not programmatic `.focus()`), so we Tab there manually.
 */
async function tabToAndReadFocus(
  page: Page,
  testid: string,
  max = 20
): Promise<{
  outlineStyle: string;
  outlineWidth: string;
  outlineColor: string;
  boxShadow: string;
}> {
  for (let i = 0; i < max; i += 1) {
    const current = await page.evaluate(
      () =>
        (document.activeElement as HTMLElement | null)?.getAttribute('data-testid') ?? null
    );
    if (current === testid) break;
    await page.keyboard.press('Tab');
    if (i === max - 1) {
      throw new Error(`Could not tab to ${testid} within ${max} presses`);
    }
  }
  return page.evaluate(() => {
    const el = document.activeElement as HTMLElement | null;
    if (!el) throw new Error('No active element');
    const cs = window.getComputedStyle(el);
    return {
      outlineStyle: cs.outlineStyle,
      outlineWidth: cs.outlineWidth,
      outlineColor: cs.outlineColor,
      boxShadow: cs.boxShadow,
    };
  });
}

function assertVisibleFocus(
  label: string,
  styles: {
    outlineStyle: string;
    outlineWidth: string;
    outlineColor: string;
    boxShadow: string;
  }
): void {
  // Visible focus = non-zero outline-width + non-transparent color, OR a
  // non-"none" box-shadow. WCAG 2.4.7 (Focus Visible) + 1.4.11 (Non-text
  // Contrast ≥ 3:1) require SOMETHING perceivable; one of these two
  // channels must be present.
  const widthPx = parseFloat(styles.outlineWidth);
  const outlineVisible =
    styles.outlineStyle !== 'none' &&
    widthPx > 0 &&
    styles.outlineColor !== 'transparent' &&
    !/rgba?\([^)]*,\s*0\s*\)/.test(styles.outlineColor);
  const shadowVisible = styles.boxShadow !== 'none' && styles.boxShadow !== '';
  if (!outlineVisible && !shadowVisible) {
    throw new Error(
      `${label}: no visible focus indicator. outline=${styles.outlineStyle}/${styles.outlineWidth}/${styles.outlineColor}, box-shadow=${styles.boxShadow}`
    );
  }
}

async function captureFocusSnapshot(
  _page: Page,
  locator: Locator,
  name: string
): Promise<void> {
  // Pixel snapshot as human-review evidence. We do NOT use toHaveScreenshot's
  // baseline comparison here because CI font rendering varies; the computed-
  // style assertion above is the deterministic contract.
  await locator.screenshot({
    path: path.join(EVIDENCE_DIR, `focus-${name}.png`),
  });
}

test.describe('a11y focus-visible (task_whkrcpuz ac_c3e08b72)', () => {
  test.beforeEach(async ({ page }) => {
    await mockAuth(page);
  });

  test('SignIn: email, password, submit all show focus ring on Tab', async ({
    page,
  }) => {
    await page.goto('/signin');
    await expect(page.getByTestId('signin-root')).toBeVisible();

    const emailStyles = await tabToAndReadFocus(page, 'signin-email');
    assertVisibleFocus('signin-email', emailStyles);
    await captureFocusSnapshot(page, page.getByTestId('signin-email'), 'signin-email');

    const passwordStyles = await tabToAndReadFocus(page, 'signin-password');
    assertVisibleFocus('signin-password', passwordStyles);
    await captureFocusSnapshot(
      page,
      page.getByTestId('signin-password'),
      'signin-password'
    );

    // Fill so submit is enabled (:disabled doesn't preclude focus but the
    // focus ring rendering may differ; test both the real enabled state).
    await page.getByTestId('signin-email').fill('ada@example.com');
    await page.getByTestId('signin-password').fill('hunter22!');

    // Reset keyboard focus to the top of the document and Tab to submit.
    await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());
    const submitStyles = await tabToAndReadFocus(page, 'signin-submit');
    assertVisibleFocus('signin-submit', submitStyles);
    await captureFocusSnapshot(page, page.getByTestId('signin-submit'), 'signin-submit');
  });

  test('Settings: primary (sign out) and secondary (back) CTAs both show focus', async ({
    page,
  }) => {
    // Sign in → /dashboard → /settings via keyboard so :focus-visible engages.
    await page.goto('/signin');
    await page.getByTestId('signin-email').fill('ada@example.com');
    await page.getByTestId('signin-password').fill('hunter22!');
    // Tab to submit then press Enter — avoid .click() for this suite.
    await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());
    // Tab three times (email, password, submit) — brittle but fine.
    for (let i = 0; i < 20; i += 1) {
      const t = await page.evaluate(
        () =>
          (document.activeElement as HTMLElement | null)?.getAttribute('data-testid') ?? null
      );
      if (t === 'signin-submit') break;
      await page.keyboard.press('Tab');
    }
    await page.keyboard.press('Enter');
    await page.waitForURL('**/dashboard', { timeout: 5000 });

    await page.goto('/settings');
    await expect(page.getByTestId('settings-root')).toBeVisible();

    // Primary CTA = sign-out.
    const signOutStyles = await tabToAndReadFocus(page, 'settings-signout');
    assertVisibleFocus('settings-signout', signOutStyles);
    await captureFocusSnapshot(
      page,
      page.getByTestId('settings-signout'),
      'settings-signout'
    );

    // Secondary CTA = back link.
    const backStyles = await tabToAndReadFocus(page, 'settings-back');
    assertVisibleFocus('settings-back', backStyles);
    await captureFocusSnapshot(page, page.getByTestId('settings-back'), 'settings-back');
  });
});
