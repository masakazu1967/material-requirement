import { expect, test, type Page } from '@playwright/test';
import { FakeApi } from './fakeApi';

// 振る舞いの例（画面）。実装より先に書いた。画面 1〜4 の主要な流れ。 [AC1.1.1、AC2.3.1、AC6.2.1〜AC6.2.4]

async function fillHeader(page: Page) {
  await page.getByTestId('input-construction').fill('K-100');
  await page.getByTestId('input-date').fill('2026-12-24');
}

async function addLine(page: Page, quantity: string) {
  await page.getByTestId('select-item').selectOption({ index: 1 });
  await page.getByTestId('input-quantity').fill(quantity);
  await page.getByTestId('btn-add-line').click();
}

test('申請者が提出し、承認者が承認すると、承認済みになる（画面 2 → 1 → 3 → 4 → 3 → 1）', async ({
  browser,
}) => {
  const api = new FakeApi();
  const context = await browser.newContext();
  const applicant = await context.newPage();
  const approver = await context.newPage();
  await api.install(applicant, 'applicant');
  await api.install(approver, 'approver');

  await applicant.goto('/new');
  await fillHeader(applicant);
  await addLine(applicant, '10');
  await expect(applicant.getByTestId('line-row')).toHaveCount(1);
  await applicant.getByTestId('btn-submit').click();

  await expect(applicant).toHaveURL('/');
  await expect(applicant.getByTestId('request-row')).toHaveCount(1);
  await expect(applicant.getByTestId('status-badge').first()).toHaveText('承認待ち');

  await approver.goto('/approvals');
  await expect(approver.getByTestId('approval-row')).toHaveCount(1);
  await approver.getByTestId('approval-row').first().getByRole('link').click();
  await expect(approver.getByTestId('detail-construction')).toHaveText('K-100');
  await approver.getByTestId('btn-approve').click();
  await expect(approver).toHaveURL('/approvals');
  await expect(approver.getByTestId('empty-state')).toBeVisible();

  await applicant.goto('/');
  await expect(applicant.getByTestId('status-badge').first()).toHaveText('承認済み');
  await context.close();
});

test('キーボードだけで、申請の入力から承認までできる', async ({ browser }) => {
  const api = new FakeApi();
  const context = await browser.newContext();
  const applicant = await context.newPage();
  const approver = await context.newPage();
  await api.install(applicant, 'applicant');
  await api.install(approver, 'approver');

  await applicant.goto('/new');
  await applicant.getByTestId('input-construction').focus();
  await applicant.keyboard.type('K-200');
  // 日付の欄は、年月日の 3 つの区切りに分かれ、並びは環境の言語で決まるため、値の入力は fill で行う。
  await applicant.getByTestId('input-date').fill('2026-12-24');
  // macOS の Chromium は、閉じた選択欄で矢印キーを押すと一覧を開くため、選択は selectOption で行う。
  await applicant.getByTestId('select-item').selectOption({ index: 1 });
  await applicant.getByTestId('select-item').focus();
  await applicant.keyboard.press('Tab');
  await applicant.keyboard.press('ControlOrMeta+A');
  await applicant.keyboard.type('2.5');
  await applicant.keyboard.press('Enter'); // 明細に足す
  await expect(applicant.getByTestId('line-row')).toHaveCount(1);
  await applicant.getByTestId('btn-submit').focus();
  await applicant.keyboard.press('Enter');
  await expect(applicant).toHaveURL('/');

  await approver.goto('/approvals');
  await approver.getByTestId('approval-row').first().getByRole('link').focus();
  await approver.keyboard.press('Enter');
  await approver.getByTestId('btn-approve').focus();
  await approver.keyboard.press('Enter');
  await expect(approver).toHaveURL('/approvals');
  await expect(approver.getByTestId('empty-state')).toBeVisible();
  await context.close();
});

test('入力の誤りは、項目の横に出て、入力済みの内容が残る。101 行目は足せない', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page, 'applicant');
  await page.goto('/new');
  await page.getByTestId('input-construction').fill('12345678901');
  await page.getByTestId('btn-submit').click();
  await expect(page.getByTestId('field-error-constructionNumber')).toBeVisible();
  await expect(page.getByTestId('field-error-desiredDeliveryDate')).toBeVisible();
  await expect(page.getByTestId('field-error-lines')).toBeVisible();
  await expect(page.getByTestId('input-construction')).toHaveValue('12345678901');
  expect(api.submitted).toHaveLength(0);

  await page.getByTestId('select-item').selectOption({ index: 1 });
  await page.getByTestId('input-quantity').fill('1');
  for (let i = 0; i < 100; i++) await page.getByTestId('btn-add-line').click();
  await expect(page.getByTestId('line-row')).toHaveCount(100);
  await expect(page.getByTestId('btn-add-line')).toBeDisabled();
  await expect(page.getByTestId('line-limit-message')).toBeVisible();
});

test('スマートフォンの幅で、横にあふれず、縦に 1 列で並ぶ', async ({ browser }) => {
  const api = new FakeApi();
  const context = await browser.newContext({ viewport: { width: 375, height: 667 } });
  const page = await context.newPage();
  await api.install(page, 'applicant');
  await page.goto('/new');
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(overflow).toBeLessThanOrEqual(0);
  const a = await page.getByTestId('input-construction').boundingBox();
  const b = await page.getByTestId('input-date').boundingBox();
  expect(Math.abs(a!.x - b!.x)).toBeLessThan(2); // 同じ列
  expect(b!.y).toBeGreaterThan(a!.y + a!.height - 1); // 縦に並ぶ
  await page.goto('/');
  const overflowList = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(overflowList).toBeLessThanOrEqual(0);
  await context.close();
});

test('英語に切り替えると、文言と状況の名前が英語になる。空の一覧は、導線を示す', async ({
  page,
}) => {
  const api = new FakeApi();
  await api.install(page, 'applicant');
  await page.goto('/');
  await expect(page.getByTestId('empty-state')).toContainText('申請がありません');
  await expect(page.getByTestId('link-new-request')).toBeVisible();
  await page.getByTestId('lang-toggle').click();
  await expect(page.getByTestId('empty-state')).toContainText('No requests yet');
  await page.goto('/new');
  await fillHeader(page);
  await addLine(page, '1');
  await page.getByTestId('btn-submit').click();
  await expect(page.getByTestId('status-badge').first()).toHaveText('Pending approval');
});
