// 資格（EntraID の Bearer トークン）の取得。資格は Authorization ヘッダーで送り、Cookie には置かない。
export interface AuthProvider {
  getToken(): Promise<string>;
}

/** 試験用: window.__TEST_TOKEN__（画面の流れの試験が差し込む）をそのまま返す。 */
export class TestAuth implements AuthProvider {
  async getToken(): Promise<string> {
    return (window as unknown as { __TEST_TOKEN__?: string }).__TEST_TOKEN__ ?? 'test-token';
  }
}

interface MsalLike {
  initialize(): Promise<void>;
  handleRedirectPromise(): Promise<unknown>;
  getActiveAccount(): unknown;
  getAllAccounts(): unknown[];
  setActiveAccount(account: unknown): void;
  loginRedirect(request: { scopes: string[] }): Promise<void>;
  acquireTokenSilent(request: {
    scopes: string[];
    account: unknown;
  }): Promise<{ accessToken: string }>;
}

/** EntraID のシングルサインオン（MSAL）。ログインしていなければ、ログインへ移す。 */
export class EntraAuth implements AuthProvider {
  private ready: Promise<void> | null = null;

  constructor(
    private readonly msal: MsalLike,
    private readonly scopes: string[],
  ) {}

  private init(): Promise<void> {
    this.ready ??= (async () => {
      await this.msal.initialize();
      await this.msal.handleRedirectPromise();
      const account = this.msal.getActiveAccount() ?? this.msal.getAllAccounts()[0];
      if (account) this.msal.setActiveAccount(account);
    })();
    return this.ready;
  }

  async getToken(): Promise<string> {
    await this.init();
    const account = this.msal.getActiveAccount();
    if (!account) {
      await this.msal.loginRedirect({ scopes: this.scopes });
      return new Promise<string>(() => undefined); // 画面がログインへ移るので、戻らない
    }
    const result = await this.msal.acquireTokenSilent({ scopes: this.scopes, account });
    return result.accessToken;
  }
}

export async function createAuth(
  env: Record<string, string | undefined> = import.meta.env,
): Promise<AuthProvider> {
  if (env.VITE_AUTH_MODE === 'test') return new TestAuth();
  const { PublicClientApplication } = await import('@azure/msal-browser');
  const app = new PublicClientApplication({
    auth: {
      clientId: env.VITE_ENTRA_CLIENT_ID ?? '',
      authority: `https://login.microsoftonline.com/${env.VITE_ENTRA_TENANT_ID ?? ''}`,
      redirectUri: window.location.origin,
    },
    cache: { cacheLocation: 'sessionStorage' },
  });
  return new EntraAuth(app as unknown as MsalLike, [env.VITE_API_SCOPE ?? '']);
}
