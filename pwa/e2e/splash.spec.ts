import { test, expect } from '@playwright/test';

test.describe('Splash → Sign In redirect', () => {
  test('unauthenticated visit redirects / to /signin', async ({ page, context }) => {
    // Ensure no auth token is present in the browser context.
    await context.clearCookies();
    await page.goto('/');
    await page.evaluate(() => window.localStorage.removeItem('spendly:auth'));

    // Reload so the Splash probe runs with a known-clean localStorage.
    await page.goto('/');

    // The splash should redirect to /signin within its max minimum-display window.
    await page.waitForURL('**/signin', { timeout: 5000 });
    await expect(page).toHaveURL(/\/signin$/);
    await expect(page.getByRole('heading', { level: 1, name: 'Sign In' })).toBeVisible();
  });
});
