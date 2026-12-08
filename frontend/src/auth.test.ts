import { describe, expect, it, vi } from 'vitest';
import { createAuth, EntraAuth, TestAuth } from './auth';

function msal(account: unknown) {
  return {
    initialize: vi.fn(async () => undefined),
    handleRedirectPromise: vi.fn(async () => null),
    getActiveAccount: vi.fn(() => account),
    getAllAccounts: vi.fn(() => []),
    setActiveAccount: vi.fn(),
    loginRedirect: vi.fn(async () => undefined),
    acquireTokenSilent: vi.fn(async () => ({ accessToken: 'at' })),
  };
}

describe('auth', () => {
  it('試験用の資格は window の値を返す', async () => {
    (window as unknown as { __TEST_TOKEN__?: string }).__TEST_TOKEN__ = 'abc';
    expect(await new TestAuth().getToken()).toBe('abc');
    delete (window as unknown as { __TEST_TOKEN__?: string }).__TEST_TOKEN__;
    expect(await new TestAuth().getToken()).toBe('test-token');
  });

  it('ログイン済みなら、静かに資格を取る', async () => {
    const m = msal({ id: 1 });
    expect(await new EntraAuth(m, ['s']).getToken()).toBe('at');
    expect(m.loginRedirect).not.toHaveBeenCalled();
  });

  it('ログインしていなければ、ログインへ移す', async () => {
    const m = msal(null);
    void new EntraAuth(m, ['s']).getToken();
    await vi.waitFor(() => expect(m.loginRedirect).toHaveBeenCalledWith({ scopes: ['s'] }));
  });

  it('試験の方式では MSAL を読み込まない', async () => {
    expect(await createAuth({ VITE_AUTH_MODE: 'test' })).toBeInstanceOf(TestAuth);
  });
});
