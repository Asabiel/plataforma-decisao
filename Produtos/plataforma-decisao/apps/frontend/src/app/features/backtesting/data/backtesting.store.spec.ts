import { describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { BacktestingApiService } from './backtesting-api.service';
import { BacktestingStore } from './backtesting.store';
import { BacktestDivergenceDto, BacktestJobDto, progressPercent } from '../models/backtest.model';

const job: BacktestJobDto = {
  id: 'job-1',
  engineType: 'NATIVE',
  engineKey: 'credito',
  name: 'Teste',
  status: 'COMPLETED',
  sourceType: 'UPLOAD_CSV',
  baselineVersion: 1,
  candidateTarget: 'DRAFT',
  candidateVersion: null,
  primaryOutputField: 'decisao',
  totalRows: 100,
  processedRows: 50,
  changedRows: 10,
  errorRows: 0,
  impactSummary: null,
  errorMessage: null,
  createdAt: '2026-12-25T12:00:00Z',
  completedAt: '2026-12-25T12:01:00Z',
};

const sampleDiv: BacktestDivergenceDto = {
  id: 'div-1',
  jobId: 'job-1',
  rowIndex: 2,
  inputMasked: { score: 680 },
  baselineOutput: { decisao: 'NEGADO' },
  candidateOutput: { decisao: 'APROVADO' },
  changed: true,
  errorMessage: null,
  fromValue: 'NEGADO',
  toValue: 'APROVADO',
};

function makeApiMock() {
  return {
    list: vi.fn().mockReturnValue(of({ items: [job], page: 0, size: 20, totalElements: 1, totalPages: 1 })),
    detail: vi.fn().mockReturnValue(of(job)),
    divergences: vi.fn().mockReturnValue(of({ items: [sampleDiv], page: 0, size: 20, totalElements: 1, totalPages: 1 })),
    submit: vi.fn().mockReturnValue(of(job)),
    cancel: vi.fn().mockReturnValue(of({ ...job, status: 'CANCELLED' })),
    exportUrl: vi.fn().mockImplementation((_t, _k, id, fmt) => `/api/report/${id}.${fmt}`),
  };
}

function setup(api = makeApiMock()) {
  TestBed.configureTestingModule({ providers: [{ provide: BacktestingApiService, useValue: api }] });
  return { api, store: TestBed.inject(BacktestingStore) };
}

function httpError(status: number, code: string, detail: string): HttpErrorResponse {
  return new HttpErrorResponse({
    status,
    statusText: 'Error',
    error: { title: code, status, detail, code },
  });
}

describe('BacktestingStore & model', () => {
  it('calcula percentual de progresso e trata bordas', () => {
    expect(progressPercent(job)).toBe(50);
    expect(progressPercent({ ...job, totalRows: 0, processedRows: 10 })).toBe(0);
    expect(progressPercent({ ...job, totalRows: -10, processedRows: 10 })).toBe(0);
    expect(progressPercent({ ...job, totalRows: 100, processedRows: 0 })).toBe(0);
    expect(progressPercent({ ...job, totalRows: 3, processedRows: 1 })).toBe(33);
    expect(progressPercent({ ...job, totalRows: 100, processedRows: 200 })).toBe(100);
  });

  it('lista jobs com sucesso, trata items nulos e erro HTTP', async () => {
    const api = makeApiMock();
    const { store } = setup(api);

    await store.loadJobs('NATIVE', 'credito');
    expect(api.list).toHaveBeenCalledWith('NATIVE', 'credito');
    expect(store.loading()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.jobs()).toHaveLength(1);

    api.list.mockReturnValueOnce(of({ items: null, page: 0, size: 20, totalElements: 0, totalPages: 0 }));
    await store.loadJobs('NATIVE', 'credito');
    expect(store.jobs()).toEqual([]);

    api.list.mockReturnValueOnce(throwError(() => httpError(500, 'INTERNAL_ERROR', 'Erro ao listar')));
    await store.loadJobs('NATIVE', 'credito');
    expect(store.loading()).toBe(false);
    expect(store.error()?.code).toBe('INTERNAL_ERROR');
  });

  it('submete backtest com sucesso e trata erro HTTP', async () => {
    const api = makeApiMock();
    const { store } = setup(api);
    const meta = {
      name: 'Simulação',
      baselineVersion: 1,
      candidateTarget: 'DRAFT' as const,
      primaryOutputField: 'decisao',
      sourceType: 'UPLOAD_CSV' as const,
    };
    const file = new File(['score\n700\n'], 'dados.csv', { type: 'text/csv' });

    const ok = await store.submit('NATIVE', 'credito', meta, file);
    expect(ok).toBe(true);
    expect(api.submit).toHaveBeenCalledWith('NATIVE', 'credito', meta, file);
    expect(store.selected()?.id).toBe('job-1');
    expect(store.error()).toBeNull();
    expect(api.list).toHaveBeenCalledTimes(1);

    api.submit.mockReturnValueOnce(throwError(() => httpError(413, 'BACKTEST_FILE_TOO_LARGE', 'Muito grande')));
    const failed = await store.submit('NATIVE', 'credito', meta, file);
    expect(failed).toBe(false);
    expect(store.error()?.code).toBe('BACKTEST_FILE_TOO_LARGE');
  });

  it('seleciona job COMPLETED com divergências, limpa estado em RUNNING e trata erros', async () => {
    const api = makeApiMock();
    const { store } = setup(api);

    await store.selectJob('NATIVE', 'credito', 'job-1');
    expect(api.detail).toHaveBeenCalledWith('NATIVE', 'credito', 'job-1');
    expect(api.divergences).toHaveBeenCalledWith('NATIVE', 'credito', 'job-1');
    expect(store.selected()?.id).toBe('job-1');
    expect(store.divergences()).toHaveLength(1);
    expect(store.filterTransition()).toBeNull();

    // aplica filtro e depois seleciona job com div.items nulo
    await store.filterByTransition('NATIVE', 'credito', 'NEGADO', 'APROVADO');
    expect(store.filterTransition()).toEqual({ from: 'NEGADO', to: 'APROVADO' });

    api.detail.mockReturnValueOnce(of(job));
    api.divergences.mockReturnValueOnce(of({ items: null, page: 0, size: 20, totalElements: 0, totalPages: 0 }));
    await store.selectJob('NATIVE', 'credito', 'job-1');
    expect(store.filterTransition()).toBeNull();
    expect(store.divergences()).toEqual([]);

    // job RUNNING não deve chamar api.divergences e deve limpar divergências anteriores
    api.detail.mockReturnValueOnce(of({ ...job, id: 'job-2', status: 'RUNNING' }));
    api.divergences.mockClear();
    await store.selectJob('NATIVE', 'credito', 'job-2');
    expect(store.selected()?.id).toBe('job-2');
    expect(store.divergences()).toEqual([]);
    expect(api.divergences).not.toHaveBeenCalled();

    api.detail.mockReturnValueOnce(throwError(() => httpError(404, 'BACKTEST_NOT_FOUND', 'Não encontrado')));
    await store.selectJob('NATIVE', 'credito', 'missing');
    expect(store.error()?.code).toBe('BACKTEST_NOT_FOUND');
  });

  it('filtra por transição apenas quando há job selecionado e trata erro HTTP', async () => {
    const api = makeApiMock();
    const { store } = setup(api);

    await store.filterByTransition('NATIVE', 'credito', 'NEGADO', 'APROVADO');
    expect(api.divergences).not.toHaveBeenCalled();
    expect(store.filterTransition()).toBeNull();

    await store.selectJob('NATIVE', 'credito', 'job-1');
    api.divergences.mockClear();

    await store.filterByTransition('NATIVE', 'credito', 'NEGADO', 'APROVADO');
    expect(store.filterTransition()).toEqual({ from: 'NEGADO', to: 'APROVADO' });
    expect(api.divergences).toHaveBeenCalledWith('NATIVE', 'credito', 'job-1', 'NEGADO', 'APROVADO');
    expect(store.divergences()).toHaveLength(1);

    api.divergences.mockReturnValueOnce(of({ items: null, page: 0, size: 20, totalElements: 0, totalPages: 0 }));
    await store.filterByTransition('NATIVE', 'credito', 'APROVADO', 'NEGADO');
    expect(store.divergences()).toEqual([]);

    api.divergences.mockReturnValueOnce(throwError(() => httpError(500, 'INTERNAL_ERROR', 'Erro filtro')));
    await store.filterByTransition('NATIVE', 'credito', 'A', 'B');
    expect(store.error()?.code).toBe('INTERNAL_ERROR');
  });

  it('cancela job com sucesso, trata erro HTTP e gera exportUrl', async () => {
    const api = makeApiMock();
    const { store } = setup(api);

    await store.cancel('NATIVE', 'credito', 'job-1');
    expect(api.cancel).toHaveBeenCalledWith('NATIVE', 'credito', 'job-1');
    expect(store.selected()?.status).toBe('CANCELLED');
    expect(store.error()).toBeNull();
    expect(api.list).toHaveBeenCalledTimes(1);

    api.cancel.mockReturnValueOnce(throwError(() => httpError(409, 'INVALID_STATUS', 'Já finalizado')));
    await store.cancel('NATIVE', 'credito', 'job-1');
    expect(store.error()?.code).toBe('INVALID_STATUS');

    expect(store.exportUrl('NATIVE', 'credito', 'job-1', 'csv')).toBe('/api/report/job-1.csv');
    expect(store.exportUrl('NATIVE', 'credito', 'job-1', 'json')).toBe('/api/report/job-1.json');
    expect(api.exportUrl).toHaveBeenCalledWith('NATIVE', 'credito', 'job-1', 'csv');
    expect(api.exportUrl).toHaveBeenCalledWith('NATIVE', 'credito', 'job-1', 'json');
  });
});
