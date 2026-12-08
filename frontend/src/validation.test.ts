import { describe, expect, it } from 'vitest';
import type { Draft } from './types';
import { isValidQuantity, MAX_LINES, validateDraft } from './validation';

const line = { itemId: 'i', itemName: 'n', unit: 'u', quantity: '1.00' };
const valid = (): Draft => ({
  constructionNumber: 'K-001',
  desiredDeliveryDate: '2030-01-31',
  workflowId: 'w',
  lines: [line],
});

describe('isValidQuantity', () => {
  it.each(['0.01', '1', '99999.99', '12.5'])('受け付ける: %s', (text) => {
    expect(isValidQuantity(text)).toBe(true);
  });
  it.each(['0', '0.00', '100000', '1.234', '-1', 'abc', '', '1e3'])('断る: %s', (text) => {
    expect(isValidQuantity(text)).toBe(false);
  });
});

describe('validateDraft', () => {
  it('正しい入力には誤りが無い', () => {
    expect(validateDraft(valid())).toEqual({});
  });
  it('工事番号は 1〜10 文字（前後の空白は数えない）', () => {
    expect(validateDraft({ ...valid(), constructionNumber: '  ' }).constructionNumber).toBe(
      'errConstruction',
    );
    expect(
      validateDraft({ ...valid(), constructionNumber: '12345678901' }).constructionNumber,
    ).toBe('errConstruction');
    expect(
      validateDraft({ ...valid(), constructionNumber: ' 1234567890 ' }).constructionNumber,
    ).toBeUndefined();
  });
  it('希望納期は日付の形でなければ誤り', () => {
    expect(validateDraft({ ...valid(), desiredDeliveryDate: '' }).desiredDeliveryDate).toBe(
      'errDate',
    );
    expect(
      validateDraft({ ...valid(), desiredDeliveryDate: '2030-13-45' }).desiredDeliveryDate,
    ).toBe('errDate');
  });
  it('ワークフロー未選択と、明細が 0 行または 101 行は誤り', () => {
    expect(validateDraft({ ...valid(), workflowId: '' }).workflowId).toBe('errWorkflow');
    expect(validateDraft({ ...valid(), lines: [] }).lines).toBe('errLines');
    expect(validateDraft({ ...valid(), lines: Array(MAX_LINES + 1).fill(line) }).lines).toBe(
      'errLines',
    );
    expect(validateDraft({ ...valid(), lines: Array(MAX_LINES).fill(line) }).lines).toBeUndefined();
  });
});
