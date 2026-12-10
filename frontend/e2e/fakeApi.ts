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

interface StoredItem {
  itemId: string;
  name: string;
  category: string;
  unit: string;
  identifier: string;
  itemNo: number;
  status: string;
  version: number;
}

export class FakeApi {
  requests: StoredRequest[] = [];
  submitted: unknown[] = [];
  /** 物品の検索で受けた問い合わせの文字列（取り消しや待ちの確認に使う）。 */
  searches: string[] = [];
  catalog: StoredItem[] = ITEMS.map((i, n) => ({
    ...i,
    itemNo: n + 1,
    status: 'active',
    version: 1,
  }));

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

  private fold(text: string): string {
    return text
      .normalize('NFKC')
      .toLowerCase()
      .replace(/[ァ-ヶ]/g, (c) => String.fromCharCode(c.charCodeAt(0) - 0x60));
  }

  private searchItems(route: Route, url: URL) {
    this.searches.push(url.search);
    const words = this.fold(url.searchParams.get('q') ?? '')
      .split(/\s+/)
      .filter(Boolean);
    const category = url.searchParams.get('category');
    const status = url.searchParams.get('status') ?? 'active';
    const page = Number(url.searchParams.get('page') ?? '1');
    const found = this.catalog
      .filter((i) => words.every((w) => this.fold(i.name).includes(w)))
      .filter((i) => !category || i.category === category)
      .filter((i) => status === 'all' || i.status === status)
      .sort((a, b) => (this.fold(a.name) < this.fold(b.name) ? -1 : 1));
    const size = 20;
    const totalPages = Math.ceil(found.length / size);
    const body: Record<string, unknown> = {
      items: found.slice((page - 1) * size, page * size),
      page,
      totalPages,
    };
    if (page < totalPages) body.nextCursor = `c${page + 1}`;
    if (page > 1) body.prevCursor = `c${page - 1}`;
    return this.json(route, 200, body);
  }

  private registerItem(
    route: Route,
    body: { name: string; category: string; unit: string; confirmDuplicate?: boolean },
  ) {
    const duplicates = this.catalog.filter(
      (i) => this.fold(i.name) === this.fold(body.name.trim()) && i.category === body.category,
    );
    if (duplicates.length > 0 && !body.confirmDuplicate)
      return this.problem(
        route,
        409,
        'duplicate-item',
        '同じ名前と種類の物品があります。',
        'Duplicate.',
        {
          duplicates: duplicates.map((d) => ({ ...d })),
        },
      );
    const no = this.catalog.length + 1;
    const created = {
      itemId: `00000000-0000-4000-8000-0000000002${String(no).padStart(2, '0')}`,
      name: body.name.trim(),
      category: body.category,
      unit: body.unit,
      identifier: String(no),
      itemNo: no,
      status: 'active',
      version: 1,
    };
    this.catalog.push(created);
    return this.json(route, 201, created, { ETag: '"1"' });
  }

  private updateItem(
    route: Route,
    itemId: string,
    ifMatch: string | undefined,
    body: { name: string; category: string; unit: string; status?: string },
  ) {
    const found = this.catalog.find((i) => i.itemId === itemId);
    if (!found) return this.problem(route, 404, 'item-not-found', '見つかりません。', 'Not found.');
    if (ifMatch !== `"${found.version}"`)
      return this.problem(route, 412, 'stale-version', '更新されています。', 'Stale.');
    Object.assign(found, {
      ...body,
      version: found.version + 1,
      status: body.status ?? found.status,
    });
    return this.json(route, 200, found, { ETag: `"${found.version}"` });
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
    if (path === '/items/options')
      return this.json(route, 200, { categories: ['金具', '電材'], units: ['個', '本', 'm'] });
    if (path === '/items' && method === 'GET') return this.searchItems(route, url);
    if (path === '/items' && method === 'POST')
      return this.registerItem(route, request.postDataJSON());
    const itemPath = path.match(/^\/items\/([^/]+)$/);
    if (itemPath && method === 'PUT')
      return this.updateItem(
        route,
        itemPath[1],
        request.headers()['if-match'],
        request.postDataJSON(),
      );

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
          const item = this.catalog.find((i) => i.itemId === l.itemId)!;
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
