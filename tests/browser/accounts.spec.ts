import { expect, test } from '../../web/node_modules/@playwright/test';
import AxeBuilder from '../../web/node_modules/@axe-core/playwright';

test('service status displays database readiness and returns to sign-in', async ({page}) => {
  await page.goto('/');
  await page.getByRole('button', {name:'Service status'}).click();
  await expect(page.getByText('Ready · database connected')).toBeVisible();
  await page.getByRole('button', {name:'Back to workspace'}).click();
  await expect(page.getByRole('heading', {name:'Sign in to FinLedger'})).toBeVisible();
});

test('an invalidated analyst session clears the operations workspace', async ({ page }) => {
  await page.goto('/');
  await page.getByLabel('Demo user').selectOption('sam');
  await page.getByLabel('Local demo password').fill(process.env.DEMO_PASSWORD!);
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Review and investigate' })).toBeVisible();
  const session = await (await page.request.get('/api/v1/session')).json();
  expect((await page.request.delete('/api/v1/session', { headers: { 'X-CSRF-TOKEN': session.csrfToken } })).status()).toBe(204);
  await page.getByRole('button', { name: 'Refresh operations' }).click();
  await expect(page.getByRole('heading', { name: 'Sign in to FinLedger' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Review and investigate' })).toHaveCount(0);
});

test('customer signs in, inspects exact opening balances and activity, then signs out', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Sign in to FinLedger' })).toBeVisible();
  await page.getByLabel('Demo user').selectOption('mina');
  await page.getByLabel('Local demo password').fill(process.env.DEMO_PASSWORD!);
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Your accounts' })).toBeVisible();
  await expect(page.getByText('€1000.00', { exact: true })).toBeVisible();
  await expect(page.getByText('€250.00', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'View Everyday activity' }).click();
  await expect(page.getByText('OPENING-1')).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByRole('heading', { name: 'Sign in to FinLedger' })).toBeVisible();
  await expect(page.getByText('€1000.00', { exact: true })).toHaveCount(0);
});

test('sign-in is keyboard operable and has no horizontal overflow', async ({ page }) => {
  await page.goto('/');
  await page.getByLabel('Demo user').focus();
  await page.keyboard.press('Tab');
  await expect(page.getByLabel('Local demo password')).toBeFocused();
  await page.keyboard.type(process.env.DEMO_PASSWORD!);
  await page.keyboard.press('Tab');
  await expect(page.getByRole('button', { name: 'Sign in', exact: true })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('heading', { name: 'Your accounts' })).toBeVisible();
  for (const width of [320, 390, 768, 1440]) {
    await page.setViewportSize({ width, height: 900 });
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  }
  await page.evaluate(() => { document.documentElement.style.zoom = '2'; });
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  await page.getByRole('button', {name:'Review transfer', exact:true}).scrollIntoViewIfNeeded();
  await expect(page.getByRole('button', {name:'Review transfer', exact:true})).toBeVisible();
  await page.evaluate(() => { document.documentElement.style.zoom = ''; });
});
