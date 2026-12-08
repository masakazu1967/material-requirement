import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { ApiError, type Api } from './api';
import { ApiContext } from './common';
import { I18nProvider } from './i18n';
import { ApprovalsPage, MyRequestsPage, NewRequestPage, RequestDetailPage } from './pages';

const item = { itemId: 'i1', name: '鉄筋', category: '鋼材', unit: '本', identifier: 'ab12cd34' };
const workflow = { workflowId: 'w1', name: '標準', accepting: true };

function api(overrides: Partial<Record<keyof Api, unknown>> = {}): Api {
  return {
    me: vi.fn(),
    workflows: vi.fn(async () => [workflow]),
    items: vi.fn(async () => ({ items: [item], page: 1, totalPages: 1 })),
    myRequests: vi.fn(async () => ({ items: [], page: 1, totalPages: 1 })),
    approvals: vi.fn(async () => ({ items: [], page: 1, totalPages: 1 })),
    detail: vi.fn(),
    submit: vi.fn(async () => ({ requestId: 'r1', status: 'pending', version: 1 })),
    approve: vi.fn(async () => ({ requestId: 'r1', status: 'approved', version: 2 })),
    ...overrides,
  } as unknown as Api;
}

function renderAt(path: string, fake: Api, lang: 'ja' | 'en' = 'ja') {
  return render(
    <I18nProvider initial={lang}>
      <ApiContext.Provider value={fake}>
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route path="/" element={<MyRequestsPage />} />
            <Route path="/new" element={<NewRequestPage />} />
            <Route path="/approvals" element={<ApprovalsPage />} />
            <Route path="/requests/:requestId" element={<RequestDetailPage />} />
          </Routes>
        </MemoryRouter>
      </ApiContext.Provider>
    </I18nProvider>,
  );
}

const row = {
  requestId: 'r1',
  constructionNumber: 'K-001',
  status: 'pending',
  submittedAt: '2030-01-02T03:04:05Z',
  firstItemName: '鉄筋',
  lineCount: 2,
  desiredDeliveryDate: '2030-02-01',
  applicantName: '山田',
};

const detail = {
  requestId: 'r1',
  version: '1',
  constructionNumber: 'K-001',
  status: 'pending',
  applicantName: '山田',
  desiredDeliveryDate: '2030-02-01',
  workflowName: '標準',
  lines: [{ itemName: '鉄筋', quantity: '3.00', unitName: '本' }],
  decisions: [{ approverName: '佐藤', result: 'pending' }],
};

describe('自分の申請の一覧', () => {
  it('申請が無いときは、空の案内と、新しい申請への入口を出す', async () => {
    renderAt('/', api());
    expect(await screen.findByTestId('empty-state')).toBeInTheDocument();
    expect(screen.getByTestId('link-new-request')).toBeInTheDocument();
  });

  it('状況は文字で示し、言語を切り替えると英語の文字になる', async () => {
    const fake = api({ myRequests: vi.fn(async () => ({ items: [row], page: 1, totalPages: 1 })) });
    renderAt('/', fake, 'en');
    expect(await screen.findByTestId('status-badge')).toHaveTextContent('Pending approval');
  });

  it('読み込みに失敗したら、誤りと再読み込みを出す', async () => {
    const myRequests = vi
      .fn()
      .mockRejectedValueOnce(
        new ApiError(503, {
          type: 'urn:material-request:problem:upstream-unavailable',
          title: 't',
          status: 503,
        }),
      )
      .mockResolvedValueOnce({ items: [], page: 1, totalPages: 1 });
    renderAt('/', api({ myRequests }));
    await userEvent.click(await screen.findByTestId('btn-retry'));
    expect(await screen.findByTestId('empty-state')).toBeInTheDocument();
    expect(myRequests).toHaveBeenCalledTimes(2);
  });
});

describe('承認待ちの一覧', () => {
  it('空と、行を出し分ける', async () => {
    renderAt('/approvals', api());
    expect(await screen.findByTestId('empty-state')).toBeInTheDocument();
  });

  it('行から内容へのリンクがある', async () => {
    renderAt(
      '/approvals',
      api({ approvals: vi.fn(async () => ({ items: [row], page: 1, totalPages: 1 })) }),
    );
    const rowEl = await screen.findByTestId('approval-row');
    expect(rowEl.querySelector('a')).toHaveAttribute('href', '/requests/r1');
  });
});

describe('申請の入力', () => {
  async function fill(user: ReturnType<typeof userEvent.setup>) {
    await user.type(await screen.findByTestId('input-construction'), 'K-001');
    await user.type(screen.getByTestId('input-date'), '2030-02-01');
  }

  it('項目が空のまま提出すると、項目の横に誤りが出て、提出はされない', async () => {
    const fake = api();
    const user = userEvent.setup();
    renderAt('/new', fake);
    await user.click(await screen.findByTestId('btn-submit'));
    expect(screen.getByTestId('field-error-constructionNumber')).toBeInTheDocument();
    expect(screen.getByTestId('field-error-lines')).toBeInTheDocument();
    expect(fake.submit).not.toHaveBeenCalled();
  });

  it('物品を選ばずに足すと、誤りが出る。数量が不正でも同じ', async () => {
    const user = userEvent.setup();
    renderAt('/new', api());
    await user.click(await screen.findByTestId('btn-add-line'));
    expect(screen.getByTestId('line-error')).toBeInTheDocument();
    await user.selectOptions(screen.getByTestId('select-item'), 'i1');
    await user.clear(screen.getByTestId('input-quantity'));
    await user.type(screen.getByTestId('input-quantity'), '0');
    await user.click(screen.getByTestId('btn-add-line'));
    expect(screen.getByTestId('line-error')).toHaveTextContent('0.01');
  });

  it('明細を足し、数量で Enter を押しても足せる。提出すると冪等キー付きで送る', async () => {
    const fake = api();
    const user = userEvent.setup();
    renderAt('/new', fake);
    await fill(user);
    await user.selectOptions(screen.getByTestId('select-item'), 'i1');
    await user.click(screen.getByTestId('btn-add-line'));
    await user.type(screen.getByTestId('input-quantity'), '{Enter}');
    expect(screen.getAllByTestId('line-row')).toHaveLength(2);
    await user.click(screen.getByTestId('btn-submit'));
    await waitFor(() => expect(fake.submit).toHaveBeenCalledOnce());
    const [body, key] = (fake.submit as ReturnType<typeof vi.fn>).mock.calls[0] as [
      { lines: unknown[]; workflowId: string },
      string,
    ];
    expect(body.lines).toHaveLength(2);
    expect(body.workflowId).toBe('w1');
    expect(key).toMatch(/[0-9a-f-]{36}/);
  });

  it('サーバーの誤りが出ても、入力した内容は残る', async () => {
    const submit = vi.fn(async () => {
      throw new ApiError(503, {
        type: 'urn:material-request:problem:upstream-unavailable',
        title: 't',
        status: 503,
      });
    });
    const user = userEvent.setup();
    renderAt('/new', api({ submit }));
    await fill(user);
    await user.selectOptions(screen.getByTestId('select-item'), 'i1');
    await user.click(screen.getByTestId('btn-add-line'));
    await user.click(screen.getByTestId('btn-submit'));
    expect(await screen.findByTestId('error-banner')).toBeInTheDocument();
    expect(screen.getByTestId('input-construction')).toHaveValue('K-001');
    expect(screen.getAllByTestId('line-row')).toHaveLength(1);
  });
});

describe('申請の内容と承認', () => {
  it('承認待ちなら承認でき、承認すると、一覧へ戻る', async () => {
    const fake = api({ detail: vi.fn(async () => detail) });
    const user = userEvent.setup();
    renderAt('/requests/r1', fake);
    expect(await screen.findByTestId('detail-construction')).toHaveTextContent('K-001');
    await user.click(screen.getByTestId('btn-approve'));
    await waitFor(() => expect(fake.approve).toHaveBeenCalledWith('r1', '1', expect.any(String)));
    expect(await screen.findByTestId('empty-state')).toBeInTheDocument();
  });

  it('承認済みの申請には、承認の操作が出ない', async () => {
    renderAt(
      '/requests/r1',
      api({ detail: vi.fn(async () => ({ ...detail, status: 'approved' })) }),
    );
    await screen.findByTestId('detail-construction');
    expect(screen.queryByTestId('btn-approve')).not.toBeInTheDocument();
  });

  it('版が古いときは、誤りを出して、承認の操作は残る', async () => {
    const approve = vi.fn(async () => {
      throw new ApiError(412, {
        type: 'urn:material-request:problem:stale-version',
        title: 't',
        status: 412,
      });
    });
    const user = userEvent.setup();
    renderAt('/requests/r1', api({ detail: vi.fn(async () => detail), approve }));
    await user.click(await screen.findByTestId('btn-approve'));
    expect(await screen.findByTestId('error-banner')).toBeInTheDocument();
    expect(screen.getByTestId('btn-approve')).toBeEnabled();
  });
});
