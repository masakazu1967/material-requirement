import { describe, expect, it, vi } from 'vitest';
import { ApiError, createApi } from './api';

function fakeFetch(status: number, body: unknown, headers: Record<string, string> = {}) {
  return vi.fn(async () => new Response(JSON.stringify(body), { status, headers }));
}

describe('createApi', () => {
  it('資格、要求の識別子、冪等キーを付けて提出する', async () => {
    const fetchImpl = fakeFetch(201, { requestId: 'r', status: 'pending', version: 1 });
    const api = createApi(async () => 'tok', { fetchImpl });
    await api.submit(
      { constructionNumber: 'K', desiredDeliveryDate: '2030-01-01', workflowId: 'w', lines: [] },
      'key-1',
    );
    const [url, init] = fetchImpl.mock.calls[0] as unknown as [string, RequestInit];
    const headers = init.headers as Record<string, string>;
    expect(url).toBe('/api/v1/requests');
    expect(init.method).toBe('POST');
    expect(headers.Authorization).toBe('Bearer tok');
    expect(headers['Idempotency-Key']).toBe('key-1');
    expect(headers['X-Request-Id']).toMatch(/[0-9a-f-]{36}/);
  });

  it('承認は If-Match に版を付ける', async () => {
    const fetchImpl = fakeFetch(200, { requestId: 'r', status: 'approved', version: 2 });
    await createApi(async () => 't', { fetchImpl }).approve('r', '1', 'k');
    const init = (fetchImpl.mock.calls[0] as unknown as [string, RequestInit])[1];
    expect((init.headers as Record<string, string>)['If-Match']).toBe('"1"');
  });

  it('問題の応答は ApiError になり、種類を取り出せる', async () => {
    const problem = { type: 'urn:material-request:problem:stale-version', title: 't', status: 412 };
    const api = createApi(async () => 't', { fetchImpl: fakeFetch(412, problem) });
    const error = await api.detail('x').catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).kind).toBe('stale-version');
    expect((error as ApiError).status).toBe(412);
  });

  it('401 のときは、ログインの呼び出しを知らせる', async () => {
    const onUnauthenticated = vi.fn();
    const api = createApi(async () => 't', { fetchImpl: fakeFetch(401, null), onUnauthenticated });
    await expect(api.me()).rejects.toBeInstanceOf(ApiError);
    expect(onUnauthenticated).toHaveBeenCalledOnce();
  });

  it('本文が JSON でない誤りでも、状態の番号で ApiError にする', async () => {
    const fetchImpl = vi.fn(async () => new Response('oops', { status: 500 }));
    const error = await createApi(async () => 't', { fetchImpl })
      .me()
      .catch((e: unknown) => e);
    expect((error as ApiError).kind).toBe('unknown');
    expect((error as ApiError).message).toBe('HTTP 500');
  });

  it('一覧は頁の番号を問い合わせに付ける', async () => {
    const fetchImpl = fakeFetch(200, { items: [], page: 2, totalPages: 2 });
    await createApi(async () => 't', { fetchImpl }).myRequests(2);
    expect((fetchImpl.mock.calls[0] as unknown as [string])[0]).toBe('/api/v1/requests?page=2');
  });
});
