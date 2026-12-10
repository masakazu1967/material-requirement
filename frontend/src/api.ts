import type {
  ApprovalRow,
  Item,
  ItemInputBody,
  ItemOptions,
  ItemQuery,
  ItemSearchPage,
  Me,
  MyRequestRow,
  Page,
  ProblemBody,
  RequestDetail,
  Workflow,
} from './types';

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly problem: ProblemBody | null,
  ) {
    super(problem?.title ?? `HTTP ${status}`);
  }

  get kind(): string {
    return this.problem?.type.split(':').pop() ?? 'unknown';
  }
}

export interface SubmitBody {
  constructionNumber: string;
  desiredDeliveryDate: string;
  workflowId: string;
  lines: { itemId: string; quantity: number }[];
}

export interface CommandResult {
  requestId: string;
  status: string;
  version: number;
}

type TokenSource = () => Promise<string>;

/** サーバーの API。操作ごとに X-Request-Id を作り、変更の操作には冪等キーを付ける。 */
export function createApi(
  getToken: TokenSource,
  options: { baseUrl?: string; fetchImpl?: typeof fetch; onUnauthenticated?: () => void } = {},
) {
  const base = options.baseUrl ?? '/api/v1';
  const doFetch = options.fetchImpl ?? ((...args: Parameters<typeof fetch>) => fetch(...args));

  async function call<T>(
    path: string,
    init: {
      method?: string;
      headers?: Record<string, string>;
      body?: unknown;
      signal?: AbortSignal;
    } = {},
  ): Promise<{ data: T; etag: string | null }> {
    const token = await getToken();
    const response = await doFetch(`${base}${path}`, {
      method: init.method ?? 'GET',
      headers: {
        Authorization: `Bearer ${token}`,
        'X-Request-Id': crypto.randomUUID(),
        Accept: 'application/json',
        ...(init.body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        ...init.headers,
      },
      body: init.body !== undefined ? JSON.stringify(init.body) : undefined,
      signal: init.signal,
    });
    if (!response.ok) {
      if (response.status === 401) options.onUnauthenticated?.();
      const problem = (await response.json().catch(() => null)) as ProblemBody | null;
      throw new ApiError(response.status, problem);
    }
    return { data: (await response.json()) as T, etag: response.headers.get('ETag') };
  }

  const query = (params: Record<string, string | number | undefined>) => {
    const entries = Object.entries(params).filter(([, v]) => v !== undefined);
    return entries.length ? `?${new URLSearchParams(entries.map(([k, v]) => [k, String(v)]))}` : '';
  };

  return {
    me: () => call<Me>('/me').then((r) => r.data),
    workflows: () => call<Workflow[]>('/workflows').then((r) => r.data),
    items: () => call<Page<Item>>('/items').then((r) => r.data),
    /** 物品の検索。入力のたびに前の検索を取り消せるよう、signal を受け取る。 */
    searchItems: (params: ItemQuery, signal?: AbortSignal) =>
      call<ItemSearchPage>(`/items${query({ ...params })}`, { signal }).then((r) => r.data),
    itemOptions: () => call<ItemOptions>('/items/options').then((r) => r.data),
    registerItem: (body: ItemInputBody) =>
      call<Item>('/items', { method: 'POST', body }).then((r) => r.data),
    updateItem: (id: string, version: number, body: ItemInputBody) =>
      call<Item>(`/items/${id}`, {
        method: 'PUT',
        body,
        headers: { 'If-Match': `"${version}"` },
      }).then((r) => r.data),
    myRequests: (page = 1) =>
      call<Page<MyRequestRow>>(`/requests${query({ page })}`).then((r) => r.data),
    approvals: (page = 1) =>
      call<Page<ApprovalRow>>(`/approvals${query({ page })}`).then((r) => r.data),
    detail: (id: string) => call<RequestDetail>(`/requests/${id}`).then((r) => r.data),
    submit: (body: SubmitBody, idempotencyKey: string) =>
      call<CommandResult>('/requests', {
        method: 'POST',
        body,
        headers: { 'Idempotency-Key': idempotencyKey },
      }).then((r) => r.data),
    approve: (id: string, version: string, idempotencyKey: string) =>
      call<CommandResult>(`/requests/${id}/approve`, {
        method: 'POST',
        headers: { 'If-Match': `"${version}"`, 'Idempotency-Key': idempotencyKey },
      }).then((r) => r.data),
  };
}

export type Api = ReturnType<typeof createApi>;
