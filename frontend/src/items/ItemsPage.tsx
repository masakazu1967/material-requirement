import { useState } from 'react';
import { useI18n } from '../i18n';
import type { Item } from '../types';
import { ItemForm } from './ItemForm';
import { ItemSearchPanel } from './ItemSearchPanel';

type Mode = { kind: 'none' } | { kind: 'new'; name: string } | { kind: 'edit'; item: Item };

/** 画面 6: 物品の管理（検索、登録、更新、使用停止）。 */
export function ItemsPage() {
  const { t } = useI18n();
  const [mode, setMode] = useState<Mode>({ kind: 'none' });
  const [refresh, setRefresh] = useState(0);
  const [notice, setNotice] = useState<string | null>(null);

  return (
    <section>
      <h1>{t('itemsTitle')}</h1>
      {notice ? (
        <p role="status" data-testid="item-notice">
          {notice}
        </p>
      ) : null}
      {mode.kind === 'none' ? (
        <button
          type="button"
          data-testid="btn-new-item"
          onClick={() => {
            setNotice(null);
            setMode({ kind: 'new', name: '' });
          }}
        >
          {t('itemNewTitle')}
        </button>
      ) : (
        <ItemForm
          key={mode.kind === 'edit' ? mode.item.itemId : `new-${mode.name}`}
          item={mode.kind === 'edit' ? mode.item : undefined}
          initialName={mode.kind === 'new' ? mode.name : ''}
          onCancel={() => setMode({ kind: 'none' })}
          onDone={() => {
            setNotice(mode.kind === 'edit' ? t('itemUpdated') : t('itemRegistered'));
            setMode({ kind: 'none' });
            setRefresh((n) => n + 1);
          }}
        />
      )}
      <ItemSearchPanel
        showStatusFilter
        refreshKey={refresh}
        onEdit={(item) => {
          setNotice(null);
          setMode({ kind: 'edit', item });
        }}
        onRegister={(name) => {
          setNotice(null);
          setMode({ kind: 'new', name });
        }}
      />
    </section>
  );
}
