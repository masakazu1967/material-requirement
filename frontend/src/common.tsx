import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { ApiError, type Api } from './api';
import { useI18n, type MessageKey } from './i18n';
import type { Status } from './types';

export const ApiContext = createContext<Api | null>(null);

export function useApi(): Api {
  const api = useContext(ApiContext);
  if (!api) throw new Error('ApiContext がありません');
  return api;
}

/** 誤りの文。サーバーが日本語と英語の文を返していれば、選んだ言語の文を出す。 */
export function useErrorText() {
  const { lang, t } = useI18n();
  return (error: unknown): string => {
    if (error instanceof ApiError) {
      const text = error.problem?.messages?.[lang];
      if (text) return text;
      const byKind: Record<string, MessageKey> = {
        unauthenticated: 'errUnauthenticated',
        forbidden: 'errForbidden',
        'not-an-employee': 'errNotAnEmployee',
        'upstream-unavailable': 'errUnavailable',
        conflict: 'errConflict',
        'stale-version': 'errStale',
        'request-in-progress': 'errInProgress',
        'rate-limited': 'errRateLimited',
        'item-not-found': 'errItemNotFound',
      };
      return t(byKind[error.kind] ?? 'errUnknown');
    }
    return t('errUnknown');
  };
}

export interface LoadState<T> {
  data: T | null;
  loading: boolean;
  error: unknown;
  reload: () => void;
}

/** 読み込みの状態。空と、読み込みの失敗を、別に扱えるようにする。 */
export function useLoad<T>(loader: () => Promise<T>, deps: unknown[]): LoadState<T> {
  const [data, setData] = useState<T | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [tick, setTick] = useState(0);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const stableLoader = useCallback(loader, deps);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    stableLoader()
      .then((value) => !cancelled && setData(value))
      .catch((e: unknown) => !cancelled && setError(e))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [stableLoader, tick]);

  return { data, loading, error, reload: () => setTick((n) => n + 1) };
}

/** 状況は、色だけでなく、文字でも示す。 [BR7.3] */
export function StatusBadge({ status }: { status: Status }) {
  const { t } = useI18n();
  const key = `status_${status}` as MessageKey;
  return (
    <span className={`badge badge-${status}`} data-testid="status-badge">
      {t(key)}
    </span>
  );
}

export function LoadError({ error, onRetry }: { error: unknown; onRetry: () => void }) {
  const { t } = useI18n();
  const text = useErrorText();
  return (
    <div role="alert" className="error-banner" data-testid="error-banner">
      <p>{error instanceof ApiError ? text(error) : t('loadFailed')}</p>
      <button type="button" onClick={onRetry} data-testid="btn-retry">
        {t('retry')}
      </button>
    </div>
  );
}

export function formatDate(iso: string): string {
  return iso.slice(0, 10);
}
