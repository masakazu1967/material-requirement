import type { Page, Route } from '@playwright/test';

// 画面の流れの試験のための、API のテスト用の代わり（外部の接続は使わない）。
// 2 つの画面（申請者と承認者）が、同じ状態を共有できる。

type Who = 'applicant' | 'approver';

const USERS: Record<Who, { employeeId: string; name: string; roles: string[] }> = {
  applicant: { employeeId: 'emp-applicant', name: '申請 太郎', roles: [] },
  approver: { employeeId: 'emp-approver-1', name: '承認 一郎', roles: ['approver'] },
};

const ITEMS = [
  {
    itemId: '00000000-0000-4000-8000-000000000001',
    name: 'ボルト M8',
    category: '金具',
    unit: '個',
    identifier: '00000001',
  },
  {
    itemId: '00000000-0000-4000-8000-000000000003',
    name: '電線 VVF 2.0',
    category: '電材',
    unit: 'm',
    identifier: '00000003',
  },
];

interface StoredRequest {
  requestId: string;
  constructionNumber: string;
  desiredDeliveryDate: string;
  lines: { itemName: string; unitName: string; quantity: number }[];
  status: 'pending' | 'approved';
  version: number;
  submittedAt: string;
}

export class FakeApi {
  requests: StoredRequest[] = [];
  submitted: unknown[] = [];

  async install(page: Page, who: Who): Promise<void> {
    await page.addInitScript((token) => {
      (window as unknown as { __TEST_TOKEN__: string }).__TEST_TOKEN__ = token;
    }, who);
    await page.route('**/api/v1/**', (route) => this.handle(route, who));
  }

  private json(route: Route, status: number, body: unknown, headers: Record<string, string> = {}) {
    return route.fulfill({
      status,
      contentType: status >= 400 ? 'application/problem+json' : 'application/json',
      headers,
      body: JSON.stringify(body),
    });
  }

  private problem(route: Route, status: number, type: string, ja: string, en: string, extra = {}) {
    return this.json(route, status, {
      type: `urn:material-request:problem:${type}`,
      title: en,
      status,
      messages: { ja, en },
      ...extra,
    });
  }

  private async handle(route: Route, who: Who) {
    const request = route.request();
    const url = new URL(request.url());
    const path = url.pathname.replace('/api/v1', '');
    const method = request.method();
    const user = USERS[who];

    if (path === '/me') return this.json(route, 200, { ...user, departmentId: 'D-100' });
    if (path === '/workflows') {
      return this.json(route, 200, [
        {
          workflowId: 'wf-1',
          name: '標準の承認',
          departmentId: 'ALL',
          accepting: true,
          approverNames: ['承認 一郎'],
        },
      ]);
    }
    if (path === '/items') return this.json(route, 200, { items: ITEMS, page: 1, totalPages: 1 });

    if (path === '/requests' && method === 'POST') {
      const body = request.postDataJSON() as {
        constructionNumber: string;
        desiredDeliveryDate: string;
        lines: { itemId: string; quantity: number }[];
      };
      this.submitted.push(body);
      if (!request.headers()['idempotency-key'])
        return this.problem(route, 400, 'validation', '冪等キーが必要です。', 'Key required.');
      const created: StoredRequest = {
        requestId: `00000000-0000-4000-8000-0000000001${String(this.requests.length).padStart(2, '0')}`,
        constructionNumber: body.constructionNumber.trim(),
        desiredDeliveryDate: body.desiredDeliveryDate,
        lines: body.lines.map((l) => {
          const item = ITEMS.find((i) => i.itemId === l.itemId)!;
          return { itemName: item.name, unitName: item.unit, quantity: l.quantity };
        }),
        status: 'pending',
        version: 1,
        submittedAt: new Date().toISOString(),
      };
      this.requests.unshift(created);
      return this.json(
        route,
        201,
        { requestId: created.requestId, status: 'pending', version: 1 },
        { ETag: '"1"' },
      );
    }
    if (path === '/requests' && method === 'GET') {
      const mine = who === 'applicant' ? this.requests : [];
      return this.json(route, 200, {
        items: mine.map((r) => ({
          requestId: r.requestId,
          submittedAt: r.submittedAt,
          constructionNumber: r.constructionNumber,
          firstItemName: r.lines[0].itemName,
          lineCount: r.lines.length,
          desiredDeliveryDate: r.desiredDeliveryDate,
          status: r.status,
        })),
        page: 1,
        totalPages: mine.length ? 1 : 0,
      });
    }
    if (path === '/approvals') {
      const pending = who === 'approver' ? this.requests.filter((r) => r.status === 'pending') : [];
      return this.json(route, 200, {
        items: pending.map((r) => ({
          requestId: r.requestId,
          etag: String(r.version),
          applicantName: '申請 太郎',
          constructionNumber: r.constructionNumber,
          firstItemName: r.lines[0].itemName,
          lineCount: r.lines.length,
          desiredDeliveryDate: r.desiredDeliveryDate,
        })),
        page: 1,
        totalPages: pending.length ? 1 : 0,
      });
    }
    const approve = path.match(/^\/requests\/([^/]+)\/approve$/);
    if (approve && method === 'POST') {
      const found = this.requests.find((r) => r.requestId === approve[1]);
      if (!found) return this.problem(route, 404, 'not-found', '見つかりません。', 'Not found.');
      if (found.status !== 'pending')
        return this.problem(
          route,
          409,
          'conflict',
          'すでに状態が変わっています。',
          'Already changed.',
          { conflict: { currentStatus: found.status } },
        );
      if (request.headers()['if-match'] !== `"${found.version}"`)
        return this.problem(route, 412, 'stale-version', '更新されています。', 'Stale.');
      found.status = 'approved';
      found.version += 1;
      return this.json(
        route,
        200,
        { requestId: found.requestId, status: 'approved', version: found.version },
        { ETag: `"${found.version}"` },
      );
    }
    const detail = path.match(/^\/requests\/([^/]+)$/);
    if (detail && method === 'GET') {
      const found = this.requests.find((r) => r.requestId === detail[1]);
      if (!found) return this.problem(route, 404, 'not-found', '見つかりません。', 'Not found.');
      return this.json(
        route,
        200,
        {
          requestId: found.requestId,
          status: found.status,
          version: String(found.version),
          submissionRound: 1,
          applicantName: '申請 太郎',
          constructionNumber: found.constructionNumber,
          desiredDeliveryDate: found.desiredDeliveryDate,
          workflowName: '標準の承認',
          lines: found.lines,
          decisions: [
            {
              approverName: '承認 一郎',
              result: found.status === 'approved' ? 'approved' : 'pending',
            },
          ],
        },
        { ETag: `"${found.version}"` },
      );
    }
    return this.problem(route, 404, 'not-found', '見つかりません。', 'Not found.');
  }
}
