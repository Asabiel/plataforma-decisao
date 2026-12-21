import { KieDmnDraftResponse } from './kie-dmn-draft.model';
import {
  formatChecksumShort,
  formatXmlSize,
  generateKieIdempotencyKey,
  summarizeKieDraft,
} from './kie-dmn-version.model';

describe('kie-dmn-version.model', () => {
  it('deve resumir rascunho DMN ou retornar null quando ausente', () => {
    expect(summarizeKieDraft(null)).toBeNull();

    const draft: KieDmnDraftResponse = {
      id: 'd-1',
      engineKey: 'credito-dmn',
      dmnXml: '<definitions/>',
      modelSummary: {
        modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
        modelName: 'CreditoPF',
        decisionNames: ['Classificacao', 'Limite'],
        inputDataNames: ['score'],
      },
      xmlSizeBytes: 2048,
      basedOnVersion: 1,
      version: 3,
      updatedBy: 'ana',
      createdAt: '2026-11-22T10:00:00Z',
      updatedAt: '2026-11-22T10:05:00Z',
    };

    expect(summarizeKieDraft(draft)).toEqual({
      modelName: 'CreditoPF',
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      decisionCount: 2,
      inputDataCount: 1,
      xmlSizeBytes: 2048,
      draftVersion: 3,
    });
  });

  it('deve formatar checksum SHA-256 curto nas bordas (<=16 e >16) e tamanho XML em bytes/KB', () => {
    const sha = 'a1b2c3d4e5f67890abcdef1234567890abcdef1234567890abcdef12345699ff';
    expect(formatChecksumShort(sha)).toBe('a1b2c3d4e5f6…99ff');
    expect(formatChecksumShort(' curto ')).toBe('curto');
    expect(formatChecksumShort('0123456789abcdef')).toBe('0123456789abcdef');
    expect(formatChecksumShort('0123456789abcdefg')).toBe('0123456789ab…defg');

    expect(formatXmlSize(-1)).toBe('0 B');
    expect(formatXmlSize(Number.NaN)).toBe('0 B');
    expect(formatXmlSize(0)).toBe('0 B');
    expect(formatXmlSize(1023)).toBe('1023 B');
    expect(formatXmlSize(1024)).toBe('1.0 KB (1024 bytes)');
    expect(formatXmlSize(1536)).toBe('1.5 KB (1536 bytes)');
  });

  it('deve gerar chave idempotente usando crypto.randomUUID ou fallback quando indisponível', () => {
    const first = generateKieIdempotencyKey();
    expect(first.length).toBeGreaterThan(8);
    expect(first.startsWith('kie-pub-')).toBe(false);

    const cryptoSpy = vi.spyOn(globalThis, 'crypto', 'get').mockReturnValue({
      randomUUID: undefined,
    } as unknown as Crypto);
    try {
      const fallback = generateKieIdempotencyKey();
      expect(fallback).toMatch(/^kie-pub-\d+-[a-z0-9]{1,8}$/);
    } finally {
      cryptoSpy.mockRestore();
    }
  });
});
