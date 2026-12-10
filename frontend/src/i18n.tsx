import { createContext, useContext, useMemo, useState, type ReactNode } from 'react';
import type { Lang } from './types';

// 画面の文言。日本語と英語を分けて持つ。対応する文言がないときは、日本語を出す。 [BR7.1、BR3.3]
export const messages = {
  ja: {
    appTitle: '物品要求サービス',
    navMine: '自分の申請',
    navNew: '新しい申請',
    navApprovals: '承認待ち',
    langToggle: 'English',
    loading: '読み込み中…',
    loadFailed: '読み込みに失敗しました。もう一度お試しください。',
    retry: '再読み込み',
    status_pending: '承認待ち',
    status_approved: '承認済み',
    status_returned: '差し戻し',
    status_withdrawn: '取り下げ',
    mineTitle: '自分の申請',
    mineEmpty: '申請がありません。',
    mineEmptyCta: '新しい申請を作る',
    colSubmittedAt: '申請日',
    colConstruction: '工事番号',
    colFirstItem: '1 行目の物品',
    colLineCount: '物品数',
    colDelivery: '希望納期',
    colStatus: '状況',
    colApplicant: '申請者',
    approvalsTitle: '承認待ちの申請',
    approvalsEmpty: '承認待ちの申請はありません。',
    open: '開く',
    newTitle: '申請の入力',
    fieldConstruction: '工事番号（10 文字まで）',
    fieldDate: '希望納期',
    fieldWorkflow: '承認ワークフロー',
    workflowSelect: '選んでください',
    linesTitle: '明細',
    fieldItem: '物品',
    itemSelect: '物品を選んでください',
    fieldQuantity: '数量（0.01〜99999.99）',
    addLine: '明細に足す',
    removeLine: '削除',
    lineLimit: '明細は 100 行までです。',
    submit: '提出する',
    submitting: '提出中…',
    selectItemFirst: '物品の選択が必要です。',
    detailTitle: '申請の内容',
    detailApplicant: '申請者',
    detailWorkflow: '承認ワークフロー',
    detailDecisions: '承認者ごとの状況',
    decision_pending: '未決',
    decision_approved: '承認',
    decision_returned: '差し戻し',
    approve: '承認する',
    approving: '承認中…',
    back: '戻る',
    errConstruction: '工事番号は 1〜10 文字で入力してください。',
    errDate: '希望納期を日付で入力してください。',
    errWorkflow: '承認ワークフローを選んでください。',
    errLines: '物品を 1 行以上追加してください。',
    errQuantity: '数量は 0.01〜99999.99（小数点以下 2 桁まで）で入力してください。',
    errUnauthenticated: 'ログインが必要です。',
    errForbidden: 'この操作の権限がありません。',
    errNotAnEmployee: '利用できません。',
    errUnavailable: 'しばらくしてからもう一度お試しください。',
    errConflict: 'この申請は、すでに状態が変わっています。',
    errStale: '申請が更新されています。読み直して、もう一度操作してください。',
    errInProgress: '処理中です。',
    errUnknown: '処理に失敗しました。もう一度お試しください。',
    changedBy: '変えた人',
    currentStatus: '現在の状況',
    navItems: '物品',
    itemsTitle: '物品の管理',
    pickerTitle: '物品を探す',
    searchLabel: '物品名（空白で区切ると、すべてを含むものを探します）',
    categoryFilter: '種類',
    categoryAll: 'すべての種類',
    statusFilter: '状態',
    statusActive: '使用中',
    statusInactive: '使用停止',
    statusAll: 'すべて',
    searching: '検索中…',
    searchNoResults: '一致する物品がありません。',
    searchRegisterCta: '「{q}」を新しい物品として登録する',
    searchHint:
      '1 文字から探せます。ひらがなとカタカナ、全角と半角、大文字と小文字は区別しません。',
    searchUnavailable: '検索が一時的に使えません。しばらくしてからもう一度お試しください。',
    rateLimited: '検索の回数が多すぎます。少し待ってからお試しください。',
    resultCount: '{n} 件目から',
    pagePrev: '前のページ',
    pageNext: '次のページ',
    pageLabel: '{page} / {total} ページ',
    itemNo: '物品番号',
    itemName: '物品名（200 文字まで）',
    itemCategory: '種類（50 文字まで）',
    itemUnit: '単位',
    itemRegister: '物品を登録する',
    itemRegistering: '登録中…',
    itemSave: '更新する',
    itemEdit: '編集',
    itemCancel: 'やめる',
    itemNewTitle: '物品の登録',
    itemEditTitle: '物品の更新',
    itemStatusField: '状態',
    itemDuplicateTitle: '同じ名前で同じ種類の物品があります。',
    itemDuplicateConfirm: '重なっていても登録する',
    itemRegistered: '登録しました。',
    itemUpdated: '更新しました。',
    itemChooseThis: 'この物品を選ぶ',
    errItemName: '物品名は 1〜200 文字で入力してください。',
    errItemCategory: '種類は 1〜50 文字で入力してください。',
    errItemUnit: '単位を選んでください。',
    errItemNotFound: '物品が見つかりません。',
    errRateLimited: '操作が多すぎます。少し待ってからお試しください。',
    errValidation: '入力に誤りがあります。',
  },
  en: {
    appTitle: 'Material Request',
    navMine: 'My requests',
    navNew: 'New request',
    navApprovals: 'Approvals',
    langToggle: '日本語',
    loading: 'Loading…',
    loadFailed: 'Failed to load. Please try again.',
    retry: 'Reload',
    status_pending: 'Pending approval',
    status_approved: 'Approved',
    status_returned: 'Returned',
    status_withdrawn: 'Withdrawn',
    mineTitle: 'My requests',
    mineEmpty: 'No requests yet.',
    mineEmptyCta: 'Create a new request',
    colSubmittedAt: 'Submitted',
    colConstruction: 'Construction no.',
    colFirstItem: 'First item',
    colLineCount: 'Items',
    colDelivery: 'Desired delivery',
    colStatus: 'Status',
    colApplicant: 'Applicant',
    approvalsTitle: 'Requests awaiting approval',
    approvalsEmpty: 'No requests awaiting approval.',
    open: 'Open',
    newTitle: 'New request',
    fieldConstruction: 'Construction number (up to 10 characters)',
    fieldDate: 'Desired delivery date',
    fieldWorkflow: 'Approval workflow',
    workflowSelect: 'Select',
    linesTitle: 'Items',
    fieldItem: 'Item',
    itemSelect: 'Select an item',
    fieldQuantity: 'Quantity (0.01 to 99999.99)',
    addLine: 'Add line',
    removeLine: 'Remove',
    lineLimit: 'A request can have at most 100 lines.',
    submit: 'Submit',
    submitting: 'Submitting…',
    selectItemFirst: 'Select an item first.',
    detailTitle: 'Request details',
    detailApplicant: 'Applicant',
    detailWorkflow: 'Approval workflow',
    detailDecisions: 'Status by approver',
    decision_pending: 'Pending',
    decision_approved: 'Approved',
    decision_returned: 'Returned',
    approve: 'Approve',
    approving: 'Approving…',
    back: 'Back',
    errConstruction: 'Enter a construction number of 1 to 10 characters.',
    errDate: 'Enter the desired delivery date as a date.',
    errWorkflow: 'Select an approval workflow.',
    errLines: 'Add at least one item line.',
    errQuantity: 'Enter a quantity from 0.01 to 99999.99 with at most 2 decimal places.',
    errUnauthenticated: 'Sign-in is required.',
    errForbidden: 'You do not have permission.',
    errNotAnEmployee: 'You are not allowed to use this service.',
    errUnavailable: 'Please try again in a moment.',
    errConflict: 'The request has already changed state.',
    errStale: 'The request was updated. Reload and try again.',
    errInProgress: 'The request is being processed.',
    errUnknown: 'Something went wrong. Please try again.',
    changedBy: 'Changed by',
    currentStatus: 'Current status',
    navItems: 'Items',
    itemsTitle: 'Manage items',
    pickerTitle: 'Find an item',
    searchLabel: 'Item name (separate words with spaces to match all of them)',
    categoryFilter: 'Category',
    categoryAll: 'All categories',
    statusFilter: 'Status',
    statusActive: 'Active',
    statusInactive: 'Inactive',
    statusAll: 'All',
    searching: 'Searching…',
    searchNoResults: 'No matching items.',
    searchRegisterCta: 'Register "{q}" as a new item',
    searchHint:
      'Search works from one character. Hiragana and katakana, full-width and half-width, and upper and lower case are treated alike.',
    searchUnavailable: 'Search is temporarily unavailable. Please try again in a moment.',
    rateLimited: 'Too many searches. Please wait a moment.',
    resultCount: 'From item {n}',
    pagePrev: 'Previous page',
    pageNext: 'Next page',
    pageLabel: 'Page {page} of {total}',
    itemNo: 'Item no.',
    itemName: 'Item name (up to 200 characters)',
    itemCategory: 'Category (up to 50 characters)',
    itemUnit: 'Unit',
    itemRegister: 'Register item',
    itemRegistering: 'Registering…',
    itemSave: 'Save changes',
    itemEdit: 'Edit',
    itemCancel: 'Cancel',
    itemNewTitle: 'Register an item',
    itemEditTitle: 'Update an item',
    itemStatusField: 'Status',
    itemDuplicateTitle: 'An item with the same name and category already exists.',
    itemDuplicateConfirm: 'Register anyway',
    itemRegistered: 'Registered.',
    itemUpdated: 'Updated.',
    itemChooseThis: 'Choose this item',
    errItemName: 'Enter an item name of 1 to 200 characters.',
    errItemCategory: 'Enter a category of 1 to 50 characters.',
    errItemUnit: 'Select a unit.',
    errItemNotFound: 'The item was not found.',
    errRateLimited: 'Too many requests. Please wait a moment.',
    errValidation: 'There are errors in the input.',
  },
} as const;

export type MessageKey = keyof (typeof messages)['ja'];

const STORAGE_KEY = 'lang';

export function translate(lang: Lang, key: string): string {
  const table = messages[lang] as Record<string, string>;
  return table[key] ?? (messages.ja as Record<string, string>)[key] ?? key;
}

export function initialLang(): Lang {
  const saved = typeof localStorage !== 'undefined' ? localStorage.getItem(STORAGE_KEY) : null;
  return saved === 'en' ? 'en' : 'ja';
}

interface I18nValue {
  lang: Lang;
  t: (key: MessageKey, params?: Record<string, string | number>) => string;
  toggle: () => void;
}

const I18nContext = createContext<I18nValue | null>(null);

export function I18nProvider({ children, initial }: { children: ReactNode; initial?: Lang }) {
  const [lang, setLang] = useState<Lang>(initial ?? initialLang());
  const value = useMemo<I18nValue>(
    () => ({
      lang,
      t: (key, params) => {
        const text = translate(lang, key);
        return params
          ? text.replace(/\{(\w+)\}/g, (_, name: string) => String(params[name] ?? `{${name}}`))
          : text;
      },
      toggle: () =>
        setLang((current) => {
          const next: Lang = current === 'ja' ? 'en' : 'ja';
          localStorage.setItem(STORAGE_KEY, next);
          document.documentElement.lang = next;
          return next;
        }),
    }),
    [lang],
  );
  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

export function useI18n(): I18nValue {
  const value = useContext(I18nContext);
  if (!value) throw new Error('I18nProvider がありません');
  return value;
}
