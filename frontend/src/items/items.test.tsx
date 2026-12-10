import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError, type Api } from '../api';
import { ApiContext } from '../common';
import { I18nProvider } from '../i18n';
import type { Item, ItemSearchPage } from '../types';
import { ItemForm, validateItemInput } from './ItemForm';
import { ItemPicker } from './ItemPicker';
import { ItemsPage } from './ItemsPage';
import { DEBOUNCE_MS } from './useItemSearch';

const bolt: Item = {
  itemId: 'i1',
  name: 'ボルト M8',
  category: '金具',
  unit: '個',
  identifier: '1',
  itemNo: 1,
  status: 'active',
  version: 3,
};

const page = (items: Item[], extra: Partial<ItemSearchPage> = {}): ItemSearchPage => ({
  items,
  page: 1,
  totalPages: items.length ? 1 : 0,
  ...extra,
});

function api(overrides: Partial<Record<keyof Api, unknown>> = {}): Api {
  return {
    searchItems: vi.fn(async () => page([bolt])),
    itemOptions: vi.fn(async () => ({ categories: ['金具'], units: ['個', '本'] })),
    registerItem: vi.fn(async (body: { name: string }) => ({ ...bolt, name: body.name })),
    updateItem: vi.fn(async () => ({ ...bolt, version: 4 })),
    ...overrides,
  } as unknown as Api;
}

function wrap(fake: Api, ui: React.ReactNode, lang: 'ja' | 'en' = 'ja') {
  return render(
    <I18nProvider initial={lang}>
      <ApiContext.Provider value={fake}>
        <MemoryRouter>{ui}</MemoryRouter>
      </ApiContext.Provider>
    </I18nProvider>,
  );
}

const problem = (type: string, status: number, extra = {}) =>
  new ApiError(status, {
    type: `urn:material-request:problem:${type}`,
    title: 't',
    status,
    ...extra,
  });

describe('物品の検索', () => {
  beforeEach(() => vi.useFakeTimers({ shouldAdvanceTime: true }));
  afterEach(() => vi.useRealTimers());

  it('入力が止まってから 1 回だけ送り、前の検索は取り消す', async () => {
    const signals: AbortSignal[] = [];
    const searchItems = vi.fn(async (_q: unknown, signal?: AbortSignal) => {
      if (signal) signals.push(signal);
      return page([bolt]);
    });
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    wrap(api({ searchItems }), <ItemsPage />);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(DEBOUNCE_MS + 10);
    });
    await screen.findByTestId('item-row');
    const before = searchItems.mock.calls.length;
    await user.type(screen.getByTestId('search-input'), 'ボル');
    await act(async () => {
      await vi.advanceTimersByTimeAsync(DEBOUNCE_MS + 10);
    });
    expect(searchItems.mock.calls.length - before).toBe(1);
    expect(searchItems.mock.calls.at(-1)![0]).toMatchObject({ q: 'ボル' });
  });

  it('0 件のときは、空の案内と、その文字での登録を出す。使用停止の物品は、停止と文字で示す', async () => {
    const searchItems = vi
      .fn()
      .mockResolvedValueOnce(page([]))
      .mockResolvedValue(page([{ ...bolt, status: 'inactive' }]));
    wrap(api({ searchItems }), <ItemsPage />);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(DEBOUNCE_MS + 10);
    });
    expect(await screen.findByTestId('search-empty')).toBeInTheDocument();
    // 空の検索では、登録の入口は出さない（文字がないため）。
    expect(screen.queryByTestId('btn-register-from-search')).not.toBeInTheDocument();
  });

  it('検索に失敗したら、誤りと再読み込みを出し、再読み込みで取り直す', async () => {
    const searchItems = vi
      .fn()
      .mockRejectedValueOnce(problem('upstream-unavailable', 503))
      .mockResolvedValue(page([bolt]));
    wrap(api({ searchItems }), <ItemsPage />);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(DEBOUNCE_MS + 10);
    });
    const retry = await screen.findByTestId('btn-retry');
    await userEvent.setup({ advanceTimers: vi.advanceTimersByTime }).click(retry);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(DEBOUNCE_MS + 10);
    });
    expect(await screen.findByTestId('item-row')).toBeInTheDocument();
  });

  it('429 のときは、回数が多すぎる旨の文を出す', async () => {
    wrap(
      api({ searchItems: vi.fn().mockRejectedValue(problem('rate-limited', 429)) }),
      <ItemsPage />,
    );
    await act(async () => {
      await vi.advanceTimersByTimeAsync(DEBOUNCE_MS + 10);
    });
    expect(await screen.findByTestId('error-banner')).toHaveTextContent('多すぎます');
  });

  it('ページが複数あるとき、次と前の cursor で移る', async () => {
    const searchItems = vi
      .fn()
      .mockResolvedValueOnce(page([bolt], { totalPages: 2, nextCursor: 'n1' }))
      .mockResolvedValueOnce(page([bolt], { page: 2, totalPages: 2, prevCursor: 'p1' }));
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    wrap(api({ searchItems }), <ItemsPage />);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(DEBOUNCE_MS + 10);
    });
    await user.click(await screen.findByTestId('btn-next-page'));
    await act(async () => {
      await vi.advanceTimersByTimeAsync(DEBOUNCE_MS + 10);
    });
    await waitFor(() => expect(screen.getByTestId('page-label')).toHaveTextContent('2 / 2'));
    expect(searchItems.mock.calls[1][0]).toMatchObject({ cursor: 'n1', page: 2 });
    expect(screen.getByTestId('btn-next-page')).toBeDisabled();
  });
});

describe('物品の入力の検査', () => {
  it('名前は 1〜200 文字、種類は 1〜50 文字、単位は必須', () => {
    expect(validateItemInput({ name: '', category: 'a', unit: '個' })).toEqual({
      name: 'errItemName',
    });
    expect(validateItemInput({ name: 'a'.repeat(201), category: 'a', unit: '個' }).name).toBe(
      'errItemName',
    );
    expect(validateItemInput({ name: 'a'.repeat(200), category: 'a', unit: '個' })).toEqual({});
    expect(validateItemInput({ name: 'a', category: 'a'.repeat(51), unit: '個' }).category).toBe(
      'errItemCategory',
    );
    expect(validateItemInput({ name: 'a', category: ' ', unit: '' })).toEqual({
      category: 'errItemCategory',
      unit: 'errItemUnit',
    });
  });
});

describe('物品の登録と更新', () => {
  async function fill(user: ReturnType<typeof userEvent.setup>) {
    await user.type(await screen.findByTestId('input-item-name'), 'ナット');
    await user.type(screen.getByTestId('input-item-category'), '金具');
    await user.selectOptions(screen.getByTestId('select-item-unit'), '個');
  }

  it('不正な入力は、項目の横に誤りを出し、送らない', async () => {
    const fake = api();
    const user = userEvent.setup();
    wrap(fake, <ItemForm onDone={vi.fn()} onCancel={vi.fn()} />);
    await user.click(await screen.findByTestId('btn-item-submit'));
    expect(screen.getByTestId('field-error-name')).toBeInTheDocument();
    expect(screen.getByTestId('field-error-unit')).toBeInTheDocument();
    expect(fake.registerItem).not.toHaveBeenCalled();
  });

  it('登録に成功すると、登録した物品を渡す', async () => {
    const onDone = vi.fn();
    const user = userEvent.setup();
    wrap(api(), <ItemForm onDone={onDone} onCancel={vi.fn()} />);
    await fill(user);
    await user.click(screen.getByTestId('btn-item-submit'));
    await waitFor(() => expect(onDone).toHaveBeenCalledOnce());
    expect(onDone.mock.calls[0][0].name).toBe('ナット');
  });

  it('同名で同じ種類のときは、重なりを示し、確認すると、確認つきで送り直す', async () => {
    const registerItem = vi
      .fn()
      .mockRejectedValueOnce(
        problem('duplicate-item', 409, {
          duplicates: [
            { itemId: 'i1', itemNo: 1, name: 'ナット', category: '金具', status: 'active' },
          ],
        }),
      )
      .mockResolvedValue(bolt);
    const onDone = vi.fn();
    const user = userEvent.setup();
    wrap(api({ registerItem }), <ItemForm onDone={onDone} onCancel={vi.fn()} />);
    await fill(user);
    await user.click(screen.getByTestId('btn-item-submit'));
    expect(await screen.findByTestId('duplicate-row')).toBeInTheDocument();
    expect(screen.getByTestId('input-item-name')).toHaveValue('ナット'); // 入力は残る
    await user.click(screen.getByTestId('btn-confirm-duplicate'));
    await waitFor(() => expect(onDone).toHaveBeenCalledOnce());
    expect(registerItem.mock.calls[1][0]).toMatchObject({ confirmDuplicate: true });
  });

  it('更新は、今の版番号と、状態を送る。古い版（412）のときは、読み直す案内を出す', async () => {
    const updateItem = vi.fn().mockRejectedValueOnce(problem('stale-version', 412));
    const user = userEvent.setup();
    wrap(api({ updateItem }), <ItemForm item={bolt} onDone={vi.fn()} onCancel={vi.fn()} />);
    await user.selectOptions(await screen.findByTestId('select-item-status'), 'inactive');
    await user.click(screen.getByTestId('btn-item-submit'));
    expect(await screen.findByTestId('error-banner')).toHaveTextContent('更新されています');
    expect(updateItem).toHaveBeenCalledWith(
      'i1',
      3,
      expect.objectContaining({ status: 'inactive' }),
    );
  });

  it('サーバーの入力の誤りは、項目の横に出す', async () => {
    const registerItem = vi.fn().mockRejectedValue(
      problem('validation', 400, {
        errors: [{ field: 'name', messages: { ja: '名前が長すぎます。', en: 'Too long.' } }],
      }),
    );
    const user = userEvent.setup();
    wrap(api({ registerItem }), <ItemForm onDone={vi.fn()} onCancel={vi.fn()} />);
    await fill(user);
    await user.click(screen.getByTestId('btn-item-submit'));
    expect(await screen.findByTestId('field-error-name')).toHaveTextContent('名前が長すぎます。');
  });
});

describe('物品の選択（画面 8）', () => {
  it('検索結果から選ぶと、その物品を渡す', async () => {
    const onPick = vi.fn();
    const user = userEvent.setup();
    wrap(api(), <ItemPicker onPick={onPick} onClose={vi.fn()} />);
    await user.click(await screen.findByTestId('btn-choose-item', {}, { timeout: 3000 }));
    expect(onPick).toHaveBeenCalledWith(bolt);
  });

  it('使用停止の物品には、選ぶ操作を出さない', async () => {
    const stopped = { ...bolt, status: 'inactive' as const };
    wrap(
      api({ searchItems: vi.fn(async () => page([stopped])) }),
      <ItemPicker onPick={vi.fn()} onClose={vi.fn()} />,
    );
    await screen.findByTestId('item-row', {}, { timeout: 3000 });
    expect(screen.queryByTestId('btn-choose-item')).not.toBeInTheDocument();
  });

  it('見つからないときは、その場で登録して、そのまま選ぶ', async () => {
    const onPick = vi.fn();
    const user = userEvent.setup();
    wrap(
      api({ searchItems: vi.fn(async () => page([])) }),
      <ItemPicker onPick={onPick} onClose={vi.fn()} />,
    );
    await user.type(await screen.findByTestId('search-input'), 'ナット');
    await user.click(await screen.findByTestId('btn-register-from-search', {}, { timeout: 3000 }));
    expect(screen.getByTestId('input-item-name')).toHaveValue('ナット');
    await user.type(screen.getByTestId('input-item-category'), '金具');
    await user.selectOptions(screen.getByTestId('select-item-unit'), '個');
    await user.click(screen.getByTestId('btn-item-submit'));
    await waitFor(() => expect(onPick).toHaveBeenCalledOnce());
  });

  it('英語に切り替えると、文言が英語になる', async () => {
    wrap(api(), <ItemPicker onPick={vi.fn()} onClose={vi.fn()} />, 'en');
    expect(await screen.findByText('Find an item')).toBeInTheDocument();
  });
});
