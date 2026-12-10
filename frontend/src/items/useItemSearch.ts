import { useEffect, useState } from 'react';
import { useApi } from '../common';
import type { ItemQuery, ItemSearchPage } from '../types';

/** 入力が止まってから検索するまでの待ち（秒の 0.3）。 */
export const DEBOUNCE_MS = 300;

export interface ItemSearchState {
  data: ItemSearchPage | null;
  loading: boolean;
  error: unknown;
  reload: () => void;
}

/**
 * 物品の検索。入力のたびに、前の検索は取り消し（AbortController）、0.3 秒の待ちのあとで 1 回だけ送る。
 * 古い応答が新しい応答を上書きすることはない。
 */
export function useItemSearch(
  query: ItemQuery,
  debounceMs = DEBOUNCE_MS,
  refreshKey = 0,
): ItemSearchState {
  const api = useApi();
  const [state, setState] = useState<Omit<ItemSearchState, 'reload'>>({
    data: null,
    loading: true,
    error: null,
  });
  const [tick, setTick] = useState(0);
  const { q, category, status, page, cursor } = query;

  useEffect(() => {
    const controller = new AbortController();
    setState((s) => ({ ...s, loading: true, error: null }));
    const timer = setTimeout(() => {
      api
        .searchItems({ q, category, status, page, cursor }, controller.signal)
        .then((data) => setState({ data, loading: false, error: null }))
        .catch((error: unknown) => {
          if (controller.signal.aborted) return;
          setState({ data: null, loading: false, error });
        });
    }, debounceMs);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [api, q, category, status, page, cursor, debounceMs, refreshKey, tick]);

  return { ...state, reload: () => setTick((n) => n + 1) };
}
