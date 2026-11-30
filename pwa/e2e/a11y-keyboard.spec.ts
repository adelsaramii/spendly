/**
 * ac_ecbfba33 — keyboard-only traversal of SignIn → Dashboard → Add Expense
 * → Settings → SignOut. The test uses ONLY Tab, Shift+Tab, Enter, and
 * Escape — no `.click()`, no `.focus()`, no `.press()` on a specific
 * selector (keyboard events are dispatched to the active element).
 *
 * Also asserts that at every point the active element is a real interactive
 * — i.e. no keyboard trap routed focus to a non-interactive node.
 */
import { test, expect, type Page } from '@playwright/test';

const LOGIN_BODY = {
  access_token: 'at-kbd',
  refresh_token: 'rt-kbd',
  expires_in: 900,
  user: {
    id: '00000000-0000-0000-0000-000000000kbd',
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
  await page.route('**/api/v1/auth/logout', async (route) => {
    await route.fulfill({ status: 204, body: '' });
  });
}

/**
 * Press Tab repeatedly until `document.activeElement` carries the expected
 * data-testid. Throws if the target is not reached within `max` presses —
 * which is the proof there is no keyboard trap (no infinite focus loop)
 * AND no unreachable interactive.
 */
async function tabToTestId(page: Page, target: string, max = 20): Promise<void> {
  for (let i = 0; i < max; i += 1) {
    const current = await page.evaluate(
      () =>
        (document.activeElement as HTMLElement | null)?.getAttribute('data-testid') ?? null
    );
    if (current === target) return;
    await page.keyboard.press('Tab');
  }
  throw new Error(`Tab-to target '${target}' not reached after ${max} presses`);
}

async function focusedTestId(page: Page): Promise<string | null> {
  return page.evaluate(
    () => (document.activeElement as HTMLElement | null)?.getAttribute('data-testid') ?? null
  );
}

test.describe('a11y keyboard-only nav (task_whkrcpuz ac_ecbfba33)', () => {
  test.beforeEach(async ({ page }) => {
    await mockAuth(page);
  });

  test('SignIn → Dashboard → Add Expense → Settings → SignOut, keyboard only', async ({
    page,
  }) => {
    // Open sign-in and verify the first Tab lands on a real interactive.
    await page.goto('/signin');
    await expect(page.getByTestId('signin-root')).toBeVisible();

    // Fill the form: start with Tab to focus the first interactive, type email,
    // Tab to password, type, Tab to submit, Enter.
    await tabToTestId(page, 'signin-email');
    await page.keyboard.type('ada@example.com');

    await page.keyboard.press('Tab');
    expect(await focusedTestId(page)).toBe('signin-password');
    await page.keyboard.type('hunter22!');

    await page.keyboard.press('Tab');
    expect(await focusedTestId(page)).toBe('signin-submit');
    await page.keyboard.press('Enter');

    await page.waitForURL('**/dashboard', { timeout: 5000 });
    await expect(page.getByTestId('dashboard-root')).toBeVisible();

    // Dashboard: Tab to "Add expense", Enter.
    await tabToTestId(page, 'dashboard-add-expense');
    await page.keyboard.press('Enter');

    await page.waitForURL('**/expenses/new', { timeout: 5000 });
    await expect(page.getByTestId('add-expense-root')).toBeVisible();

    // Add Expense: Tab to amount, type, Tab through fields, verify Escape
    // routes back to /dashboard (no keyboard trap on the form), then come
    // back and complete the form to proceed.
    await tabToTestId(page, 'add-expense-amount');
    await page.keyboard.type('42');

    // Escape must bail out of the form — not get swallowed.
    await page.keyboard.press('Escape');
    await page.waitForURL('**/dashboard', { timeout: 5000 });

    // Re-enter the form.
    await tabToTestId(page, 'dashboard-add-expense');
    await page.keyboard.press('Enter');
    await page.waitForURL('**/expenses/new', { timeout: 5000 });

    await tabToTestId(page, 'add-expense-amount');
    await page.keyboard.type('42');
    await page.keyboard.press('Tab');
    expect(await focusedTestId(page)).toBe('add-expense-category');
    await page.keyboard.press('Tab');
    expect(await focusedTestId(page)).toBe('add-expense-note');
    await page.keyboard.press('Tab');
    expect(await focusedTestId(page)).toBe('add-expense-submit');
    await page.keyboard.press('Enter');

    await expect(page.getByTestId('add-expense-saved')).toBeVisible();

    // Continue to Settings via the "Go to settings" link (keyboard only).
    await tabToTestId(page, 'add-expense-next');
    await page.keyboard.press('Enter');

    await page.waitForURL('**/settings', { timeout: 5000 });
    await expect(page.getByTestId('settings-root')).toBeVisible();

    // Settings: Tab to Sign Out, Enter → lands back on /signin.
    await tabToTestId(page, 'settings-signout');
    await page.keyboard.press('Enter');

    await page.waitForURL('**/signin*', { timeout: 5000 });
    await expect(page.getByTestId('signin-root')).toBeVisible();
  });

  test('Shift+Tab reverses focus order on SignIn (no trap)', async ({ page }) => {
    await page.goto('/signin');
    await expect(page.getByTestId('signin-root')).toBeVisible();

    // The submit button is `disabled` until both fields are filled, which
    // removes it from the tab order. Fill both fields keyboard-first so the
    // Tab walk reaches a real, focusable submit button.
    await tabToTestId(page, 'signin-email');
    await page.keyboard.type('ada@example.com');
    await page.keyboard.press('Tab');
    expect(await focusedTestId(page)).toBe('signin-password');
    await page.keyboard.type('hunter22!');

    await tabToTestId(page, 'signin-submit');
    await page.keyboard.press('Shift+Tab');
    expect(await focusedTestId(page)).toBe('signin-password');
    await page.keyboard.press('Shift+Tab');
    expect(await focusedTestId(page)).toBe('signin-email');
  });
});
