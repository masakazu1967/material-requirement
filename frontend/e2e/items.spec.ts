import { expect, test } from '@playwright/test';
import { FakeApi } from './fakeApi';

// 振る舞いの例（画面）。実装より先に書いた。画面 6（物品の管理）と画面 8（物品の選択）の主要な流れ。
// [AC1.2.1、AC5.1.1、AC5.1.2、BR10.5、BR10.9]

test('1 文字から探せて、ひらがなでもカタカナの名前に一致する', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page, 'applicant');
  await page.goto('/items');
  await expect(page.getByTestId('item-row')).toHaveCount(2);
  await page.getByTestId('search-input').fill('ぼ');
  await expect(page.getByTestId('item-row')).toHaveCount(1);
  await expect(page.getByTestId('item-name')).toHaveText('ボルト M8');
});

test('入力のたびに送らず、0.3 秒の待ちのあとで 1 回だけ送る', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page, 'applicant');
  await page.goto('/items');
  await expect(page.getByTestId('item-row')).toHaveCount(2);
  const before = api.searches.length;
  await page.getByTestId('search-input').pressSequentially('ボルト', { delay: 30 });
  await expect(page.getByTestId('item-row')).toHaveCount(1);
  expect(api.searches.length - before).toBe(1);
});

test('見つからないときは、その文字で登録できる。登録すると検索に出る', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page, 'applicant');
  await page.goto('/items');
  await page.getByTestId('search-input').fill('ナット');
  await expect(page.getByTestId('search-empty')).toBeVisible();
  await page.getByTestId('btn-register-from-search').click();
  await expect(page.getByTestId('input-item-name')).toHaveValue('ナット');
  await page.getByTestId('input-item-category').fill('金具');
  await page.getByTestId('select-item-unit').selectOption('個');
  await page.getByTestId('btn-item-submit').click();
  await expect(page.getByTestId('item-notice')).toBeVisible();
  await expect(page.getByTestId('item-row')).toHaveCount(1);
  await expect(page.getByTestId('item-name')).toHaveText('ナット');
});

test('入力の誤りは、項目の横に出る。同名で同じ種類のときは、確認を求める', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page, 'applicant');
  await page.goto('/items');
  await page.getByTestId('btn-new-item').click();
  await page.getByTestId('btn-item-submit').click();
  await expect(page.getByTestId('field-error-name')).toBeVisible();
  await expect(page.getByTestId('field-error-category')).toBeVisible();
  await expect(page.getByTestId('field-error-unit')).toBeVisible();

  await page.getByTestId('input-item-name').fill('ボルト M8');
  await page.getByTestId('input-item-category').fill('金具');
  await page.getByTestId('select-item-unit').selectOption('個');
  await page.getByTestId('btn-item-submit').click();
  await expect(page.getByTestId('duplicate-warning')).toBeVisible();
  await expect(page.getByTestId('duplicate-row')).toHaveCount(1);
  await expect(page.getByTestId('input-item-name')).toHaveValue('ボルト M8'); // 入力は残る
  await page.getByTestId('btn-confirm-duplicate').click();
  await expect(page.getByTestId('item-notice')).toBeVisible();
});

test('使用停止にすると、既定の検索から消え、状態の指定で探せる', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page, 'applicant');
  await page.goto('/items');
  await page.getByTestId('search-input').fill('ボルト');
  await page.getByTestId('btn-edit-item').click();
  await page.getByTestId('select-item-status').selectOption('inactive');
  await page.getByTestId('btn-item-submit').click();
  await expect(page.getByTestId('item-notice')).toHaveText('更新しました。');
  await expect(page.getByTestId('item-row')).toHaveCount(0);
  await page.getByTestId('filter-status').selectOption('inactive');
  await expect(page.getByTestId('item-row')).toHaveCount(1);
  await expect(page.getByTestId('item-status')).toHaveText('使用停止');
});

test('申請の入力から物品を探して選ぶ。見つからなければ、その場で登録して、申請の入力へ戻る（画面 2 → 8 → 2）', async ({
  page,
}) => {
  const api = new FakeApi();
  await api.install(page, 'applicant');
  await page.goto('/new');
  await page.getByTestId('btn-open-picker').click();
  await page.getByTestId('search-input').fill('ナット');
  await page.getByTestId('btn-register-from-search').click();
  await page.getByTestId('input-item-category').fill('金具');
  await page.getByTestId('select-item-unit').selectOption('個');
  await page.getByTestId('btn-item-submit').click();
  await expect(page.getByTestId('item-picker')).toBeHidden();
  await expect(page.getByTestId('select-item')).toContainText('ナット');
  await page.getByTestId('btn-add-line').click();
  await expect(page.getByTestId('line-row')).toHaveCount(1);
  await expect(page.getByTestId('line-row')).toContainText('ナット');
});

test('キーボードだけで、検索して、選べる', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page, 'applicant');
  await page.goto('/new');
  await page.getByTestId('btn-open-picker').focus();
  await page.keyboard.press('Enter');
  await page.getByTestId('search-input').focus();
  await page.keyboard.type('電線');
  await expect(page.getByTestId('item-row')).toHaveCount(1);
  await page.getByTestId('btn-choose-item').focus();
  await page.keyboard.press('Enter');
  await expect(page.getByTestId('select-item')).toHaveValue('00000000-0000-4000-8000-000000000003');
});

test('スマートフォンの幅で、横にあふれない', async ({ browser }) => {
  const api = new FakeApi();
  const context = await browser.newContext({ viewport: { width: 375, height: 667 } });
  const page = await context.newPage();
  await api.install(page, 'applicant');
  await page.goto('/items');
  await expect(page.getByTestId('item-row').first()).toBeVisible();
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(overflow).toBeLessThanOrEqual(0);
  await context.close();
});

test('英語に切り替えると、文言が英語になる', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page, 'applicant');
  await page.goto('/items');
  await page.getByTestId('lang-toggle').click();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Manage items');
  await page.getByTestId('search-input').fill('zzz');
  await expect(page.getByTestId('search-empty')).toContainText('No matching items.');
});
