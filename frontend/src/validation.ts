import type { Draft } from './types';

export const MAX_LINES = 100;
export const MAX_CONSTRUCTION = 10;

export type FieldErrors = Partial<
  Record<'constructionNumber' | 'desiredDeliveryDate' | 'workflowId' | 'lines', string>
>;

/** 数量: 0.01〜99999.99、小数点以下 2 桁まで。 [BR1.4] */
export function isValidQuantity(text: string): boolean {
  if (!/^\d{1,5}(\.\d{1,2})?$/.test(text.trim())) return false;
  const value = Number(text);
  return value >= 0.01 && value <= 99999.99;
}

/** 提出の前の検査（サーバーでも同じ検査をする）。値は、メッセージの鍵で返す。 [BR1.1〜BR1.3、BR2.1] */
export function validateDraft(draft: Draft): FieldErrors {
  const errors: FieldErrors = {};
  const construction = draft.constructionNumber.trim();
  if (construction.length < 1 || construction.length > MAX_CONSTRUCTION) {
    errors.constructionNumber = 'errConstruction';
  }
  if (
    !/^\d{4}-\d{2}-\d{2}$/.test(draft.desiredDeliveryDate) ||
    Number.isNaN(Date.parse(draft.desiredDeliveryDate))
  ) {
    errors.desiredDeliveryDate = 'errDate';
  }
  if (!draft.workflowId) errors.workflowId = 'errWorkflow';
  if (draft.lines.length < 1 || draft.lines.length > MAX_LINES) errors.lines = 'errLines';
  return errors;
}
