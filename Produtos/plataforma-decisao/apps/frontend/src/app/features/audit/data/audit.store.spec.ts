import { describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { AuditApiService } from './audit-api.service';
import { AuditStore } from './audit.store';
import { AuditDetailDto } from '../models/audit.model';

const detail: AuditDetailDto = {
  decisionId: 'dec-1',
  correlationId: 'corr-1',
  engineType: 'NATIVE',
  engineKey: 'credito',
  ruleVersion: 2,
  variant: 'CHAMPION',
  instanceId: 'pod-1',
  matched: true,
  appliedRuleId: 'r1',
  hasErrors: false,
  evaluationTimeMs: 1.2,
  evaluatedAt: '2026-12-25T12:00:00Z',
  expiresAt: '2027-03-25T12:00:00Z',
  inputMasked: { cpf: '***', score: 750 },
  outputMasked: { decisao: 'APROVADO' },
  trace: [{ ruleId: 'r1', status: 'MATCHED', conditions: [] }],
};

function httpError(status: number, code: string, detailMsg: string): HttpErrorResponse {
  return new HttpErrorResponse({
    status,
    statusText: 'Error',
    error: { title: code, status, detail: detailMsg, code },
  });
}

describe('AuditStore', () => {
  it('busca registros, aplica fallback em nulos e trata erro HTTP', async () => {
    const api = {
      search: vi.fn().mockReturnValue(of({ items: [detail], page: 0, size: 20, totalElements: 1, totalPages: 1 })),
      getDetail: vi.fn().mockReturnValue(of(detail)),
    };
    TestBed.configureTestingModule({ providers: [{ provide: AuditApiService, useValue: api }] });
    const store = TestBed.inject(AuditStore);

    await store.search({ engineKey: 'credito' });
    expect(api.search).toHaveBeenCalledWith({ engineKey: 'credito' });
    expect(store.loading()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.items()).toHaveLength(1);
    expect(store.total()).toBe(1);

    api.search.mockReturnValueOnce(of({ items: null, page: 0, size: 20, totalElements: null, totalPages: 0 }));
    await store.search({ engineKey: 'vazio' });
    expect(store.items()).toEqual([]);
    expect(store.total()).toBe(0);

    api.search.mockReturnValueOnce(throwError(() => httpError(400, 'INVALID_WINDOW', 'Janela inválida')));
    await store.search({ engineKey: 'erro' });
    expect(store.loading()).toBe(false);
    expect(store.error()?.code).toBe('INVALID_WINDOW');
  });

  it('carrega detalhe com trace e trata erro HTTP', async () => {
    const api = {
      search: vi.fn(),
      getDetail: vi
        .fn()
        .mockReturnValueOnce(of(detail))
        .mockReturnValueOnce(throwError(() => httpError(404, 'AUDIT_NOT_FOUND', 'Não encontrado'))),
    };
    TestBed.configureTestingModule({ providers: [{ provide: AuditApiService, useValue: api }] });
    const store = TestBed.inject(AuditStore);

    await store.loadDetail('dec-1');
    expect(api.getDetail).toHaveBeenCalledWith('dec-1');
    expect(store.loading()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.detail()?.inputMasked['cpf']).toBe('***');

    await store.loadDetail('missing');
    expect(store.loading()).toBe(false);
    expect(store.error()?.code).toBe('AUDIT_NOT_FOUND');
  });
});
