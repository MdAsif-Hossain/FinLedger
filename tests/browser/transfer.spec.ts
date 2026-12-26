import { expect, test } from '../../web/node_modules/@playwright/test';
import AxeBuilder from '../../web/node_modules/@axe-core/playwright';

test('lost committed response survives reload and safely returns the original receipt', async ({ page }) => {
  await page.goto('/');
  await page.getByLabel('Local demo password').fill(process.env.DEMO_PASSWORD!);
  await page.getByRole('button', {name:'Sign in', exact:true}).click();
  await expect(page.getByRole('heading', {name:'Your accounts'})).toBeVisible();
  await page.getByLabel('Amount in EUR').fill('75.00');
  await page.getByRole('button', {name:'Review transfer', exact:true}).click();
  let committedId = '';
  let originalKey = '';
  await page.route('**/api/v1/transfers', async route => {
    if (route.request().method() !== 'POST') return route.continue();
    originalKey = route.request().headers()['idempotency-key'];
    const response = await route.fetch();
    expect(response.status()).toBe(201);
    committedId = (await response.json()).id;
    await route.abort('failed');
  }, {times:1});
  await page.getByRole('button', {name:'Confirm transfer'}).click();
  await expect(page.getByText("We couldn't confirm the transfer. Check its status or retry safely.")).toBeVisible();
  await page.reload();
  await expect(page.getByRole('button', {name:'Retry safely'})).toBeVisible();
  const retry = page.waitForRequest(request => request.method() === 'POST' && request.url().endsWith('/api/v1/transfers'));
  await page.getByRole('button', {name:'Retry safely'}).click();
  expect((await retry).headers()['idempotency-key']).toBe(originalKey);
  await expect(page.getByText(`FL-${committedId}`, {exact:true})).toBeVisible();
  await expect(page.getByText('This transfer was already recorded. No additional money moved.')).toBeVisible();
  expect((await new AxeBuilder({page}).analyze()).violations).toEqual([]);
  await page.reload();
  await expect(page.locator('article .reference')).toHaveText(`FL-${committedId}`);
  // Undo the walkthrough through the real analyst command so each project starts at the same balances.
  await page.getByRole('button', {name:'Sign out'}).click();
  await page.getByLabel('Demo user').selectOption('sam');
  await page.getByLabel('Local demo password').fill(process.env.DEMO_PASSWORD!);
  await page.getByRole('button', {name:'Sign in', exact:true}).click();
  await page.getByRole('button', {name:`Open FL-${committedId}`, exact:true}).click();
  await page.getByRole('button', {name:'Reverse transfer', exact:true}).click();
  await page.getByRole('button', {name:'Confirm full reversal'}).click();
  await expect(page.getByText(`Corrects transfer ${committedId}`)).toBeVisible();
  const reversalReference = await page.locator('article .reference').innerText();
  await page.getByRole('button', {name:'Open original receipt'}).click();
  await expect(page.locator('article .reference')).toHaveText(`FL-${committedId}`);
  await expect(page.getByRole('heading', {name:'Transfer receipt'})).toBeFocused();
  await page.getByRole('button', {name:'Open reversal receipt'}).click();
  await expect(page.locator('article .reference')).toHaveText(reversalReference);
});

test('analyst compares an independent statement and opens its mismatch', async ({page}) => {
  await page.goto('/');
  await page.getByLabel('Demo user').selectOption('sam');
  await page.getByLabel('Local demo password').fill(process.env.DEMO_PASSWORD!);
  await page.getByRole('button', {name:'Sign in', exact:true}).click();
  await page.getByLabel('Statement CSV').setInputFiles('../fixtures/statements/mismatched.csv');
  await page.getByRole('button', {name:'Import statement'}).click();
  await expect(page.getByText('5 references · 1 matched · 4 exceptions')).toBeVisible();
  await page.getByLabel('Exception filter').selectOption('AMOUNT_MISMATCH');
  await expect(page.getByText('€20.00', {exact:true})).toBeVisible();
  await expect(page.getByText('€19.00', {exact:true})).toBeVisible();
  await page.getByRole('button', {name:'Open internal FL-102'}).click();
  await expect(page.getByText('FL-102', {exact:true})).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
});

test('held payment requires an attributed analyst approval and linked reversal', async ({page}) => {
  await page.goto('/');
  await page.getByLabel('Local demo password').fill(process.env.DEMO_PASSWORD!);
  await page.getByRole('button', {name:'Sign in', exact:true}).click();
  await page.getByLabel('Amount in EUR').fill('500.00');
  await page.getByRole('button', {name:'Review transfer', exact:true}).click();
  await page.getByRole('button', {name:'Confirm transfer'}).click();
  await expect(page.getByText('Pending review · no funds moved')).toBeVisible();
  const reference = await page.locator('article .reference').innerText();
  await page.getByRole('button', {name:'Sign out'}).click();
  await page.getByLabel('Demo user').selectOption('sam');
  await page.getByLabel('Local demo password').fill(process.env.DEMO_PASSWORD!);
  await page.getByRole('button', {name:'Sign in', exact:true}).click();
  await page.getByRole('button', {name:`Review ${reference}`, exact:true}).click();
  await page.getByLabel('Confirm amount in EUR').fill('500.00');
  await page.getByRole('button', {name:'Approve transfer'}).click();
  await expect(page.getByText('Posted', {exact:true})).toBeVisible();
  await page.getByRole('button', {name:'Reverse transfer', exact:true}).click();
  await page.getByRole('button', {name:'Confirm full reversal'}).click();
  await expect(page.getByText(`Corrects transfer ${reference.slice(3)}`)).toBeVisible();
});
