import { useState } from 'react';
import { useI18n } from '../i18n';
import type { Item } from '../types';
import { ItemForm } from './ItemForm';
import { ItemSearchPanel } from './ItemSearchPanel';

interface Props {
  onPick: (item: Item) => void;
  onClose: () => void;
}

/** 画面 8: 物品を探して選ぶ（申請の入力から開く）。見つからなければ、その場で登録して、そのまま選ぶ。 */
export function ItemPicker({ onPick, onClose }: Props) {
  const { t } = useI18n();
  const [registering, setRegistering] = useState<string | null>(null);

  return (
    <section className="picker" data-testid="item-picker" aria-label={t('pickerTitle')}>
      <h2>{t('pickerTitle')}</h2>
      {registering !== null ? (
        <ItemForm
          initialName={registering}
          onCancel={() => setRegistering(null)}
          onDone={(item) => {
            setRegistering(null);
            onPick(item);
          }}
        />
      ) : (
        <ItemSearchPanel onChoose={onPick} onRegister={(name) => setRegistering(name)} />
      )}
      <button type="button" data-testid="btn-close-picker" onClick={onClose}>
        {t('itemCancel')}
      </button>
    </section>
  );
}
