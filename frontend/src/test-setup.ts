import '@testing-library/jest-dom/vitest';

// Node 25 以降は、localStorage を持つ実験的な全体の値があり、jsdom の値を隠すことがある。
// 使えないときだけ、同じ働きの簡単な代わりを置く。
if (typeof localStorage === 'undefined' || typeof localStorage.clear !== 'function') {
  const store = new Map<string, string>();
  Object.defineProperty(globalThis, 'localStorage', {
    configurable: true,
    value: {
      getItem: (key: string) => store.get(key) ?? null,
      setItem: (key: string, value: string) => void store.set(key, String(value)),
      removeItem: (key: string) => void store.delete(key),
      clear: () => store.clear(),
    },
  });
}
