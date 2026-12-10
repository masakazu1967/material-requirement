import { useState, type FormEvent } from 'react';
import { ApiError } from '../api';
import { useApi, useErrorText, useLoad } from '../common';
import { useI18n, type MessageKey } from '../i18n';
import type { DuplicateItem, Item, ItemInputBody, ItemStatus } from '../types';

export const MAX_NAME = 200;
export const MAX_CATEGORY = 50;

type Field = 'name' | 'category' | 'unit';
type FieldErrors = Partial<Record<Field, string>>;

export function validateItemInput(body: {
  name: string;
  category: string;
  unit: string;
}): FieldErrors {
  const errors: FieldErrors = {};
  const name = body.name.trim();
  const category = body.category.trim();
  if (name.length < 1 || [...name].length > MAX_NAME) errors.name = 'errItemName';
  if (category.length < 1 || [...category].length > MAX_CATEGORY)
    errors.category = 'errItemCategory';
  if (body.unit === '') errors.unit = 'errItemUnit';
  return errors;
}

interface Props {
  /** 更新のとき、元の物品。 */
  item?: Item;
  /** 登録のとき、検索の文字を、物品名の初期値にする。 */
  initialName?: string;
  onDone: (item: Item) => void;
  onCancel: () => void;
}

/** 物品の登録と更新（画面 6）。入力の誤りは項目の横に出し、入力した内容は残す。 */
export function ItemForm({ item, initialName = '', onDone, onCancel }: Props) {
  const api = useApi();
  const { t, lang } = useI18n();
  const errorText = useErrorText();
  const options = useLoad(() => api.itemOptions(), [api]);
  const [name, setName] = useState(item?.name ?? initialName);
  const [category, setCategory] = useState(item?.category ?? '');
  const [unit, setUnit] = useState(item?.unit ?? '');
  const [status, setStatus] = useState<ItemStatus>(item?.status ?? 'active');
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [serverError, setServerError] = useState<unknown>(null);
  const [duplicates, setDuplicates] = useState<DuplicateItem[] | null>(null);
  const [busy, setBusy] = useState(false);

  async function send(confirmDuplicate: boolean) {
    const errors = validateItemInput({ name, category, unit });
    setFieldErrors(errors);
    setServerError(null);
    if (Object.keys(errors).length > 0) return;
    setBusy(true);
    const body: ItemInputBody = {
      name: name.trim(),
      category: category.trim(),
      unit,
      ...(item ? { status } : {}),
      ...(confirmDuplicate ? { confirmDuplicate: true } : {}),
    };
    try {
      const saved = item
        ? await api.updateItem(item.itemId, item.version ?? 0, body)
        : await api.registerItem(body);
      onDone(saved);
    } catch (e) {
      if (e instanceof ApiError && e.kind === 'duplicate-item') {
        setDuplicates(e.problem?.duplicates ?? []);
      } else if (e instanceof ApiError && e.kind === 'validation' && e.problem?.errors?.length) {
        const mapped: FieldErrors = {};
        for (const err of e.problem.errors) {
          const text = err.messages?.[lang];
          if (text && (err.field === 'name' || err.field === 'category' || err.field === 'unit')) {
            mapped[err.field] = text;
          }
        }
        setFieldErrors(mapped);
        if (Object.keys(mapped).length === 0) setServerError(e);
      } else {
        setServerError(e);
      }
    } finally {
      setBusy(false);
    }
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    if (busy) return;
    setDuplicates(null);
    void send(false);
  }

  // 検査の鍵（errItemName など）か、サーバーの文のどちらかが入る。
  const message = (field: Field) => {
    const value = fieldErrors[field];
    if (!value) return null;
    return (
      <p role="alert" className="field-error" data-testid={`field-error-${field}`}>
        {value.startsWith('err') ? t(value as MessageKey) : value}
      </p>
    );
  };

  const units = options.data?.units ?? [];
  const unitChoices = unit && !units.includes(unit) ? [unit, ...units] : units;

  return (
    <form onSubmit={submit} noValidate data-testid="item-form">
      <h2>{item ? t('itemEditTitle') : t('itemNewTitle')}</h2>
      <label>
        {t('itemName')}
        <input
          data-testid="input-item-name"
          value={name}
          onChange={(e) => setName(e.target.value)}
        />
      </label>
      {message('name')}
      <label>
        {t('itemCategory')}
        <input
          data-testid="input-item-category"
          list="item-categories"
          value={category}
          onChange={(e) => setCategory(e.target.value)}
        />
        <datalist id="item-categories">
          {(options.data?.categories ?? []).map((c) => (
            <option key={c} value={c} />
          ))}
        </datalist>
      </label>
      {message('category')}
      <label>
        {t('itemUnit')}
        <select
          data-testid="select-item-unit"
          value={unit}
          onChange={(e) => setUnit(e.target.value)}
        >
          <option value="">{t('workflowSelect')}</option>
          {unitChoices.map((u) => (
            <option key={u} value={u}>
              {u}
            </option>
          ))}
        </select>
      </label>
      {message('unit')}
      {item ? (
        <label>
          {t('itemStatusField')}
          <select
            data-testid="select-item-status"
            value={status}
            onChange={(e) => setStatus(e.target.value as ItemStatus)}
          >
            <option value="active">{t('statusActive')}</option>
            <option value="inactive">{t('statusInactive')}</option>
          </select>
        </label>
      ) : null}

      {duplicates ? (
        <div role="alert" className="error-banner" data-testid="duplicate-warning">
          <p>{t('itemDuplicateTitle')}</p>
          <ul>
            {duplicates.map((d) => (
              <li key={d.itemId} data-testid="duplicate-row">
                {d.itemNo} {d.name}（{d.category}）
                {d.status === 'inactive' ? ` ${t('statusInactive')}` : ''}
              </li>
            ))}
          </ul>
          <button
            type="button"
            data-testid="btn-confirm-duplicate"
            disabled={busy}
            onClick={() => void send(true)}
          >
            {t('itemDuplicateConfirm')}
          </button>
        </div>
      ) : null}
      {serverError ? (
        <div role="alert" className="error-banner" data-testid="error-banner">
          {errorText(serverError)}
        </div>
      ) : null}
      <div className="actions">
        <button type="submit" disabled={busy} data-testid="btn-item-submit">
          {busy ? t('itemRegistering') : item ? t('itemSave') : t('itemRegister')}
        </button>
        <button type="button" onClick={onCancel} data-testid="btn-item-cancel">
          {t('itemCancel')}
        </button>
      </div>
    </form>
  );
}
