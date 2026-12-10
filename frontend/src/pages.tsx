import { useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ApiError } from './api';
import { formatDate, LoadError, StatusBadge, useApi, useErrorText, useLoad } from './common';
import { useI18n, type MessageKey } from './i18n';
import { ItemPicker } from './items/ItemPicker';
import type { Draft, DraftLine, Item } from './types';
import { isValidQuantity, MAX_LINES, validateDraft, type FieldErrors } from './validation';

/** 画面 1: 自分の申請の一覧。 [BR5.4、BR5.5] */
export function MyRequestsPage() {
  const api = useApi();
  const { t } = useI18n();
  const state = useLoad(() => api.myRequests(), [api]);
  if (state.loading) return <p>{t('loading')}</p>;
  if (state.error) return <LoadError error={state.error} onRetry={state.reload} />;
  const rows = state.data?.items ?? [];
  return (
    <section>
      <h1>{t('mineTitle')}</h1>
      {rows.length === 0 ? (
        <div data-testid="empty-state">
          <p>{t('mineEmpty')}</p>
          <Link to="/new" data-testid="link-new-request">
            {t('mineEmptyCta')}
          </Link>
        </div>
      ) : (
        <ul className="cards">
          {rows.map((row) => (
            <li key={row.requestId} className="card" data-testid="request-row">
              <Link to={`/requests/${row.requestId}`}>{row.constructionNumber}</Link>
              <StatusBadge status={row.status} />
              <dl>
                <dt>{t('colSubmittedAt')}</dt>
                <dd>{formatDate(row.submittedAt)}</dd>
                <dt>{t('colFirstItem')}</dt>
                <dd>{row.firstItemName}</dd>
                <dt>{t('colLineCount')}</dt>
                <dd>{row.lineCount}</dd>
                <dt>{t('colDelivery')}</dt>
                <dd>{row.desiredDeliveryDate}</dd>
              </dl>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

/** 画面 3: 承認待ちの一覧。 [BR5.1、BR5.2] */
export function ApprovalsPage() {
  const api = useApi();
  const { t } = useI18n();
  const state = useLoad(() => api.approvals(), [api]);
  if (state.loading) return <p>{t('loading')}</p>;
  if (state.error) return <LoadError error={state.error} onRetry={state.reload} />;
  const rows = state.data?.items ?? [];
  return (
    <section>
      <h1>{t('approvalsTitle')}</h1>
      {rows.length === 0 ? (
        <p data-testid="empty-state">{t('approvalsEmpty')}</p>
      ) : (
        <ul className="cards">
          {rows.map((row) => (
            <li key={row.requestId} className="card" data-testid="approval-row">
              <Link to={`/requests/${row.requestId}`}>{row.constructionNumber}</Link>
              <dl>
                <dt>{t('colApplicant')}</dt>
                <dd>{row.applicantName ?? '-'}</dd>
                <dt>{t('colFirstItem')}</dt>
                <dd>{row.firstItemName}</dd>
                <dt>{t('colLineCount')}</dt>
                <dd>{row.lineCount}</dd>
                <dt>{t('colDelivery')}</dt>
                <dd>{row.desiredDeliveryDate}</dd>
              </dl>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

/** 画面 4: 申請の内容と承認。確認の画面は出さず、元に戻す操作もない。 [BR4.x] */
export function RequestDetailPage() {
  const api = useApi();
  const { t } = useI18n();
  const errorText = useErrorText();
  const { requestId = '' } = useParams();
  const navigate = useNavigate();
  const state = useLoad(() => api.detail(requestId), [api, requestId]);
  const key = useRef<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  if (state.loading) return <p>{t('loading')}</p>;
  if (state.error || !state.data) return <LoadError error={state.error} onRetry={state.reload} />;
  const detail = state.data;

  async function approve() {
    setBusy(true);
    setError(null);
    key.current ??= crypto.randomUUID();
    try {
      await api.approve(detail.requestId, detail.version, key.current);
      key.current = null;
      navigate('/approvals');
    } catch (e) {
      // 処理中（409 request-in-progress）のときだけ、同じキーで読み直せるよう、キーを残す。
      if (!(e instanceof ApiError && e.kind === 'request-in-progress')) key.current = null;
      setError(e);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section>
      <h1>{t('detailTitle')}</h1>
      <dl>
        <dt>{t('colConstruction')}</dt>
        <dd data-testid="detail-construction">{detail.constructionNumber}</dd>
        <dt>{t('colStatus')}</dt>
        <dd>
          <StatusBadge status={detail.status} />
        </dd>
        <dt>{t('detailApplicant')}</dt>
        <dd>{detail.applicantName ?? '-'}</dd>
        <dt>{t('colDelivery')}</dt>
        <dd>{detail.desiredDeliveryDate}</dd>
        <dt>{t('detailWorkflow')}</dt>
        <dd>{detail.workflowName}</dd>
      </dl>
      <h2>{t('linesTitle')}</h2>
      <ul className="cards">
        {detail.lines.map((line, i) => (
          <li key={i} className="card" data-testid="detail-line">
            {line.itemName} — {line.quantity} {line.unitName}
          </li>
        ))}
      </ul>
      <h2>{t('detailDecisions')}</h2>
      <ul className="cards">
        {detail.decisions.map((d, i) => (
          <li key={i} className="card" data-testid="decision-row">
            {d.approverName ?? '-'}: {t(`decision_${d.result}` as MessageKey)}
          </li>
        ))}
      </ul>
      {error ? (
        <div role="alert" className="error-banner" data-testid="error-banner">
          {errorText(error)}
        </div>
      ) : null}
      {detail.status === 'pending' ? (
        <button type="button" onClick={approve} disabled={busy} data-testid="btn-approve">
          {busy ? t('approving') : t('approve')}
        </button>
      ) : null}
    </section>
  );
}

const emptyDraft = (): Draft => ({
  constructionNumber: '',
  desiredDeliveryDate: '',
  workflowId: '',
  lines: [],
});

/** 画面 2: 申請の入力。入力の誤りは項目の横に出し、入力済みの内容は残す。 [BR1.x、BR3.2] */
export function NewRequestPage() {
  const api = useApi();
  const { t } = useI18n();
  const errorText = useErrorText();
  const navigate = useNavigate();
  const catalog = useLoad(
    async () => ({ items: (await api.items()).items, workflows: await api.workflows() }),
    [api],
  );
  const [draft, setDraft] = useState<Draft>(emptyDraft);
  const [itemId, setItemId] = useState('');
  const [picked, setPicked] = useState<Item[]>([]);
  const [pickerOpen, setPickerOpen] = useState(false);
  const [quantity, setQuantity] = useState('1');
  const [lineError, setLineError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [serverError, setServerError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);
  const key = useRef<string | null>(null);

  if (catalog.loading) return <p>{t('loading')}</p>;
  if (catalog.error || !catalog.data)
    return <LoadError error={catalog.error} onRetry={catalog.reload} />;
  const { workflows } = catalog.data;
  // 検索で選んだ物品は、一覧に無くても、選べるようにする。
  const items = [
    ...catalog.data.items,
    ...picked.filter((p) => !catalog.data!.items.some((i) => i.itemId === p.itemId)),
  ];
  const workflowId =
    draft.workflowId ||
    (workflows.length === 1 && workflows[0].accepting ? workflows[0].workflowId : '');
  const atLimit = draft.lines.length >= MAX_LINES;

  function addLine() {
    const item = items.find((i) => i.itemId === itemId);
    if (!item) return setLineError(t('selectItemFirst'));
    if (!isValidQuantity(quantity)) return setLineError(t('errQuantity'));
    setLineError(null);
    const line: DraftLine = {
      itemId: item.itemId,
      itemName: item.name,
      unit: item.unit,
      quantity: Number(quantity).toFixed(2),
    };
    setDraft((d) => ({ ...d, lines: [...d.lines, line] }));
    setFieldErrors((e) => ({ ...e, lines: undefined }));
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (busy) return;
    const current = { ...draft, workflowId };
    const errors = validateDraft(current);
    setFieldErrors(errors);
    setServerError(null);
    if (Object.keys(errors).length > 0) return;
    setBusy(true);
    key.current ??= crypto.randomUUID();
    try {
      await api.submit(
        {
          constructionNumber: current.constructionNumber.trim(),
          desiredDeliveryDate: current.desiredDeliveryDate,
          workflowId: current.workflowId,
          lines: current.lines.map((l) => ({ itemId: l.itemId, quantity: Number(l.quantity) })),
        },
        key.current,
      );
      key.current = null;
      navigate('/');
    } catch (e) {
      if (!(e instanceof ApiError && e.kind === 'request-in-progress')) key.current = null;
      setServerError(e);
    } finally {
      setBusy(false);
    }
  }

  const err = (field: keyof FieldErrors) =>
    fieldErrors[field] ? (
      <p role="alert" className="field-error" data-testid={`field-error-${field}`}>
        {t(fieldErrors[field] as MessageKey)}
      </p>
    ) : null;

  return (
    <section>
      <h1>{t('newTitle')}</h1>
      <form onSubmit={submit} noValidate>
        <label>
          {t('fieldConstruction')}
          <input
            data-testid="input-construction"
            value={draft.constructionNumber}
            onChange={(e) => setDraft({ ...draft, constructionNumber: e.target.value })}
          />
        </label>
        {err('constructionNumber')}
        <label>
          {t('fieldDate')}
          <input
            type="date"
            data-testid="input-date"
            value={draft.desiredDeliveryDate}
            onChange={(e) => setDraft({ ...draft, desiredDeliveryDate: e.target.value })}
          />
        </label>
        {err('desiredDeliveryDate')}
        <fieldset>
          <legend>{t('linesTitle')}</legend>
          <label>
            {t('fieldItem')}
            <select
              data-testid="select-item"
              value={itemId}
              onChange={(e) => setItemId(e.target.value)}
            >
              <option value="">{t('itemSelect')}</option>
              {items.map((i) => (
                <option key={i.itemId} value={i.itemId}>
                  {i.name}（{i.category}／{i.unit}／{i.identifier}）
                </option>
              ))}
            </select>
          </label>
          <button
            type="button"
            data-testid="btn-open-picker"
            aria-expanded={pickerOpen}
            onClick={() => setPickerOpen((open) => !open)}
          >
            {t('pickerTitle')}
          </button>
          <label>
            {t('fieldQuantity')}
            <input
              inputMode="decimal"
              data-testid="input-quantity"
              value={quantity}
              onChange={(e) => setQuantity(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter') {
                  e.preventDefault();
                  if (!atLimit) addLine();
                }
              }}
            />
          </label>
          <button type="button" onClick={addLine} disabled={atLimit} data-testid="btn-add-line">
            {t('addLine')}
          </button>
          {lineError ? (
            <p role="alert" className="field-error" data-testid="line-error">
              {lineError}
            </p>
          ) : null}
          {atLimit ? <p data-testid="line-limit-message">{t('lineLimit')}</p> : null}
          {err('lines')}
          <ul className="cards">
            {draft.lines.map((line, index) => (
              <li key={index} className="card" data-testid="line-row">
                {line.itemName} — {line.quantity} {line.unit}
                <button
                  type="button"
                  onClick={() =>
                    setDraft((d) => ({ ...d, lines: d.lines.filter((_, i) => i !== index) }))
                  }
                >
                  {t('removeLine')}
                </button>
              </li>
            ))}
          </ul>
        </fieldset>
        <label>
          {t('fieldWorkflow')}
          <select
            data-testid="select-workflow"
            value={workflowId}
            onChange={(e) => setDraft({ ...draft, workflowId: e.target.value })}
          >
            <option value="">{t('workflowSelect')}</option>
            {workflows.map((w) => (
              <option key={w.workflowId} value={w.workflowId} disabled={!w.accepting}>
                {w.name}
              </option>
            ))}
          </select>
        </label>
        {err('workflowId')}
        {serverError ? (
          <div role="alert" className="error-banner" data-testid="error-banner">
            {errorText(serverError)}
          </div>
        ) : null}
        <button type="submit" disabled={busy} data-testid="btn-submit">
          {busy ? t('submitting') : t('submit')}
        </button>
      </form>
      {/* 物品の検索は、入れ子の form にならないよう、申請の form の外に置く。 */}
      {pickerOpen ? (
        <ItemPicker
          onClose={() => setPickerOpen(false)}
          onPick={(item) => {
            setPicked((list) => [...list, item]);
            setItemId(item.itemId);
            setLineError(null);
            setPickerOpen(false);
          }}
        />
      ) : null}
    </section>
  );
}
