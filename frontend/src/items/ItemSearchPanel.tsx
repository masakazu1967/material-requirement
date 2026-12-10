import { useState } from 'react';
import { LoadError, useApi, useLoad } from '../common';
import { useI18n } from '../i18n';
import type { Item, ItemStatus } from '../types';
import { useItemSearch } from './useItemSearch';

interface Props {
  /** 選ぶ画面（画面 8）では、行に「この物品を選ぶ」を出す。 */
  onChoose?: (item: Item) => void;
  /** 管理の画面（画面 6）では、行に「編集」を出す。 */
  onEdit?: (item: Item) => void;
  /** 0 件のときの「新しい物品として登録する」。 */
  onRegister?: (name: string) => void;
  /** 状態の絞り込みを出す（管理の画面）。選ぶ画面は、使用中だけ。 */
  showStatusFilter?: boolean;
  /** 一覧を作り直したい（登録や更新のあと）ときに変える値。 */
  refreshKey?: number;
}

/** 物品の検索（画面 6 と画面 8 で共通）。1 文字から、0.3 秒の待ちで探し、前の検索は取り消す。 */
export function ItemSearchPanel({
  onChoose,
  onEdit,
  onRegister,
  showStatusFilter = false,
  refreshKey = 0,
}: Props) {
  const api = useApi();
  const { t } = useI18n();
  const [q, setQ] = useState('');
  const [category, setCategory] = useState('');
  const [status, setStatus] = useState<ItemStatus | 'all'>('active');
  const [page, setPage] = useState(1);
  const [cursor, setCursor] = useState<string | undefined>(undefined);
  const options = useLoad(() => api.itemOptions(), [api]);
  const search = useItemSearch(
    { q: q.trim() === '' ? undefined : q, category: category || undefined, status, page, cursor },
    undefined,
    refreshKey,
  );

  const reset = () => {
    setPage(1);
    setCursor(undefined);
  };

  const result = search.data;
  const rows = result?.items ?? [];
  const searchError = search.error;

  return (
    <section className="item-search">
      <label>
        {t('searchLabel')}
        <input
          type="search"
          data-testid="search-input"
          value={q}
          maxLength={200}
          autoComplete="off"
          onChange={(e) => {
            setQ(e.target.value);
            reset();
          }}
        />
      </label>
      <p className="hint">{t('searchHint')}</p>
      <div className="filters">
        <label>
          {t('categoryFilter')}
          <select
            data-testid="filter-category"
            value={category}
            onChange={(e) => {
              setCategory(e.target.value);
              reset();
            }}
          >
            <option value="">{t('categoryAll')}</option>
            {(options.data?.categories ?? []).map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>
        </label>
        {showStatusFilter ? (
          <label>
            {t('statusFilter')}
            <select
              data-testid="filter-status"
              value={status}
              onChange={(e) => {
                setStatus(e.target.value as ItemStatus | 'all');
                reset();
              }}
            >
              <option value="active">{t('statusActive')}</option>
              <option value="inactive">{t('statusInactive')}</option>
              <option value="all">{t('statusAll')}</option>
            </select>
          </label>
        ) : null}
      </div>

      <div aria-live="polite" data-testid="search-status">
        {search.loading ? <p data-testid="search-loading">{t('searching')}</p> : null}
      </div>

      {searchError ? (
        <LoadError error={searchError} onRetry={search.reload} />
      ) : !search.loading && rows.length === 0 ? (
        <div data-testid="search-empty">
          <p>{t('searchNoResults')}</p>
          {onRegister && q.trim() !== '' ? (
            <button
              type="button"
              data-testid="btn-register-from-search"
              onClick={() => onRegister(q.trim())}
            >
              {t('searchRegisterCta', { q: q.trim() })}
            </button>
          ) : null}
        </div>
      ) : (
        <ul className="cards" data-testid="search-results">
          {rows.map((item) => (
            <li key={item.itemId} className="card" data-testid="item-row">
              <strong data-testid="item-name">{item.name}</strong>
              {item.status === 'inactive' ? (
                <span className="badge" data-testid="item-status">
                  {t('statusInactive')}
                </span>
              ) : null}
              <dl>
                <dt>{t('itemNo')}</dt>
                <dd>{item.itemNo ?? item.identifier}</dd>
                <dt>{t('itemCategory')}</dt>
                <dd>{item.category}</dd>
                <dt>{t('itemUnit')}</dt>
                <dd>{item.unit}</dd>
              </dl>
              {onChoose && item.status !== 'inactive' ? (
                <button type="button" data-testid="btn-choose-item" onClick={() => onChoose(item)}>
                  {t('itemChooseThis')}
                </button>
              ) : null}
              {onEdit ? (
                <button type="button" data-testid="btn-edit-item" onClick={() => onEdit(item)}>
                  {t('itemEdit')}
                </button>
              ) : null}
            </li>
          ))}
        </ul>
      )}

      {result && result.totalPages > 1 ? (
        <nav className="pager" aria-label="pagination">
          <button
            type="button"
            data-testid="btn-prev-page"
            disabled={!result.prevCursor || search.loading}
            onClick={() => {
              setCursor(result.prevCursor);
              setPage(page - 1);
            }}
          >
            {t('pagePrev')}
          </button>
          <span data-testid="page-label">
            {t('pageLabel', { page: result.page, total: result.totalPages })}
          </span>
          <button
            type="button"
            data-testid="btn-next-page"
            disabled={!result.nextCursor || search.loading}
            onClick={() => {
              setCursor(result.nextCursor);
              setPage(page + 1);
            }}
          >
            {t('pageNext')}
          </button>
        </nav>
      ) : null}
    </section>
  );
}
