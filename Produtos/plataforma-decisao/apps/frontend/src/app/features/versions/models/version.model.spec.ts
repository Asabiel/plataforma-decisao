import { vi } from 'vitest';
import { generateIdempotencyKey, summarizeDraftRules } from './version.model';
import { RuleDraftResponse } from '../../rules/models/rule-draft.model';

function createDraft(enabledFlags: boolean[]): RuleDraftResponse {
  return {
    id: 'd1',
    engineKey: 'elegibilidade-credito',
    ruleType: 'DECISION_TABLE',
    hitPolicy: 'PRIORITY',
    rules: enabledFlags.map((enabled, idx) => ({
      id: `r${idx + 1}`,
      priority: 100 - idx,
      description: null,
      enabled,
      conditions: [],
      outputs: { aprovado: enabled },
    })),
    defaultOutput: {},
    basedOnVersion: null,
    version: 0,
    updatedBy: null,
    createdAt: '2026-11-20T19:00:00Z',
    updatedAt: '2026-11-20T19:00:00Z',
  };
}

describe('version.model', () => {
  it('deve contar corretamente regras totais, ativas e desabilitadas do rascunho', () => {
    expect(summarizeDraftRules(null)).toEqual({ total: 0, active: 0, disabled: 0 });
    expect(summarizeDraftRules(createDraft([]))).toEqual({ total: 0, active: 0, disabled: 0 });
    expect(summarizeDraftRules(createDraft([true, true]))).toEqual({
      total: 2,
      active: 2,
      disabled: 0,
    });
    expect(summarizeDraftRules(createDraft([false, false]))).toEqual({
      total: 2,
      active: 0,
      disabled: 2,
    });
    expect(summarizeDraftRules(createDraft([true, false, true]))).toEqual({
      total: 3,
      active: 2,
      disabled: 1,
    });
  });

  it('deve gerar Idempotency-Key com crypto.randomUUID e fallbacks quando ausente ou parcial', () => {
    const spy = vi.spyOn(globalThis.crypto, 'randomUUID').mockReturnValue('11111111-2222-4333-8444-555555555555');
    expect(generateIdempotencyKey()).toBe('11111111-2222-4333-8444-555555555555');
    spy.mockRestore();

    const originalCrypto = Object.getOwnPropertyDescriptor(globalThis, 'crypto');
    try {
      Object.defineProperty(globalThis, 'crypto', { value: {}, configurable: true });
      expect(generateIdempotencyKey()).toMatch(/^pub-\d+-[a-z0-9]+$/);

      Object.defineProperty(globalThis, 'crypto', { value: undefined, configurable: true });
      expect(generateIdempotencyKey()).toMatch(/^pub-\d+-[a-z0-9]+$/);
    } finally {
      if (originalCrypto) {
        Object.defineProperty(globalThis, 'crypto', originalCrypto);
      }
    }
  });
});
